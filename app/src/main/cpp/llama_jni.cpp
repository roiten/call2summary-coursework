// JNI-мост к llama.cpp для локального резюме звонков (CPU).
//
// Сознательно тонкий: промпт, чанкование, метрики и жизненный цикл — в Kotlin,
// здесь только загрузка GGUF, генерация с обратным вызовом на каждый токен
// и кооперативная отмена (флаг, который выставляет cancel()).

#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <string>
#include <vector>

#include "llama.h"
#include "ggml-cpu.h"

#define LOG_TAG "LlamaJni"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

/** Один загруженный GGUF + контекст инференса. */
struct Session {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    const llama_vocab *vocab = nullptr;
    std::atomic<bool> cancel{false};
    int n_ctx = 0;

    ~Session() { close(); }

    void close() {
        if (ctx != nullptr) { llama_free(ctx); ctx = nullptr; }
        if (model != nullptr) { llama_model_free(model); model = nullptr; }
        vocab = nullptr;
    }
};

jclass g_callback_class = nullptr;
jmethodID g_on_token = nullptr;

/**
 * Длина префикса [s], который заканчивается на границе символа UTF-8.
 *
 * Токенизатор режет текст по своим правилам, поэтому кусок токена может
 * обрываться посередине многобайтового символа (для кириллицы это 2 байта).
 * Отдавать такие обрывки в NewStringUTF нельзя — получим битые символы,
 * поэтому неполный хвост придерживаем до следующего токена.
 */
size_t utf8_complete_prefix(const std::string &s) {
    size_t i = 0;
    while (i < s.size()) {
        const unsigned char c = static_cast<unsigned char>(s[i]);
        size_t len = 0;
        if (c < 0x80) {
            len = 1;
        } else if ((c & 0xE0) == 0xC0) {
            len = 2;
        } else if ((c & 0xF0) == 0xE0) {
            len = 3;
        } else if ((c & 0xF8) == 0xF0) {
            len = 4;
        } else {
            // Некорректный ведущий байт: пропускаем, чтобы не застрять навсегда.
            ++i;
            continue;
        }
        if (i + len > s.size()) break;  // последовательность ещё не завершена
        i += len;
    }
    return i;
}

/** Позвать LlamaCallback.onToken(String) — вызывается на потоке генерации. */
void emit_token(JNIEnv *env, jobject callback, const std::string &text) {
    if (callback == nullptr || text.empty()) return;
    jstring jtext = env->NewStringUTF(text.c_str());
    if (jtext == nullptr) { env->ExceptionClear(); return; }
    env->CallVoidMethod(callback, g_on_token, jtext);
    env->DeleteLocalRef(jtext);
    if (env->ExceptionCheck()) env->ExceptionClear();
}

}  // namespace

extern "C" {

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *) {
    JNIEnv *env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    jclass cls = env->FindClass("app/gigastt/demo/LlamaCallback");
    if (cls == nullptr) {
        LOGE("LlamaCallback class not found");
        return JNI_ERR;
    }
    g_callback_class = static_cast<jclass>(env->NewGlobalRef(cls));
    g_on_token = env->GetMethodID(g_callback_class, "onToken", "(Ljava/lang/String;)V");
    if (g_on_token == nullptr) {
        LOGE("LlamaCallback.onToken not found");
        return JNI_ERR;
    }
    llama_backend_init();
    LOGI("llama_backend_init done");
    return JNI_VERSION_1_6;
}

/** Загружает GGUF и создаёт контекст. Возвращает хэндл или 0 при ошибке. */
JNIEXPORT jlong JNICALL
Java_app_gigastt_demo_LlamaBridge_nativeLoad(JNIEnv *env, jobject, jstring jpath, jint n_ctx,
                                             jint n_threads) {
    const char *path = env->GetStringUTFChars(jpath, nullptr);
    if (path == nullptr) return 0;

    auto *session = new Session();
    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;  // CPU-сборка: модель целиком в RAM
    // mmap: ядро подгружает страницы GGUF по мере надобности, старт не ждёт 1.4 ГБ.
    mparams.load_mode = LLAMA_LOAD_MODE_MMAP;

    session->model = llama_model_load_from_file(path, mparams);
    env->ReleaseStringUTFChars(jpath, path);
    if (session->model == nullptr) {
        LOGE("llama_model_load_from_file failed");
        delete session;
        return 0;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(n_ctx);
    // ВАЖНО: n_batch — логический максимум для ОДНОГО llama_decode.
    // Prefill отправляет промпт целиком (до n_ctx - max_tokens токенов),
    // поэтому n_batch должен быть равен контексту, иначе llama_decode отвергает
    // батч и генерация падает. Физический размер графа задаёт n_ubatch.
    cparams.n_batch = static_cast<uint32_t>(n_ctx);
    cparams.n_ubatch = static_cast<uint32_t>(n_ctx < 512 ? n_ctx : 512);
    cparams.n_threads = n_threads;
    cparams.n_threads_batch = n_threads;
    cparams.n_seq_max = 1;
    cparams.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_AUTO;

    session->ctx = llama_init_from_model(session->model, cparams);
    if (session->ctx == nullptr) {
        LOGE("llama_init_from_model failed");
        delete session;
        return 0;
    }

    session->vocab = llama_model_get_vocab(session->model);
    session->n_ctx = n_ctx;
    LOGI("model loaded: n_ctx=%d n_batch=%u n_ubatch=%u threads=%d",
         n_ctx, cparams.n_batch, cparams.n_ubatch, n_threads);
    return reinterpret_cast<jlong>(session);
}

/** Фичи CPU, зашитые в сборку ggml: dotprod/i8mm включают быстрые Q4_K-ядра. */
JNIEXPORT jstring JNICALL
Java_app_gigastt_demo_LlamaBridge_nativeCpuFeatures(JNIEnv *env, jobject) {
    char buf[160];
    snprintf(buf, sizeof(buf), "neon=%d dotprod=%d i8mm=%d fp16va=%d",
             ggml_cpu_has_neon(), ggml_cpu_has_dotprod(), ggml_cpu_has_matmul_int8(),
             ggml_cpu_has_fp16_va());
    LOGI("cpu features: %s", buf);
    return env->NewStringUTF(buf);
}

JNIEXPORT void JNICALL
Java_app_gigastt_demo_LlamaBridge_nativeFree(JNIEnv *, jobject, jlong handle) {
    auto *session = reinterpret_cast<Session *>(handle);
    if (session != nullptr) delete session;
}

/** Прерывает текущую генерацию; безопасно звать из другого потока. */
JNIEXPORT void JNICALL
Java_app_gigastt_demo_LlamaBridge_nativeCancel(JNIEnv *, jobject, jlong handle) {
    auto *session = reinterpret_cast<Session *>(handle);
    if (session != nullptr) session->cancel.store(true);
}

/**
 * Генерирует ответ на промпт, вызывая callback.onToken() на каждый кусок текста.
 * Возвращает число токенов (отрицательное — если прервали или была ошибка).
 */
JNIEXPORT jint JNICALL
Java_app_gigastt_demo_LlamaBridge_nativeGenerate(JNIEnv *env, jobject, jlong handle,
                                                 jstring jprompt, jint max_tokens,
                                                 jfloat temperature, jfloat top_p, jfloat repeat_penalty,
                                                 jobject callback) {
    auto *session = reinterpret_cast<Session *>(handle);
    if (session == nullptr || session->ctx == nullptr) return -1;
    session->cancel.store(false);

    const char *prompt_cstr = env->GetStringUTFChars(jprompt, nullptr);
    if (prompt_cstr == nullptr) return -1;
    const std::string prompt(prompt_cstr);
    env->ReleaseStringUTFChars(jprompt, prompt_cstr);

    // --- токенизация промпта ---
    std::vector<llama_token> tokens(prompt.size() + 32);
    int n_tokens = llama_tokenize(session->vocab, prompt.c_str(),
                                  static_cast<int32_t>(prompt.size()), tokens.data(),
                                  static_cast<int32_t>(tokens.size()),
                                  /*add_special=*/true, /*parse_special=*/true);
    if (n_tokens < 0) {
        LOGE("llama_tokenize returned %d", n_tokens);
        return -1;
    }
    tokens.resize(n_tokens);
    if (n_tokens == 0) return 0;

    // Страховка от переполнения контекста. Промпт уже ограничен на стороне Kotlin,
    // поэтому сюда попадаем только при рассинхроне констант — и тогда видно в логе.
    const int room = session->n_ctx - max_tokens - 8;
    if (room <= 0) {
        LOGE("n_ctx=%d too small for max_tokens=%d", session->n_ctx, max_tokens);
        return -1;
    }
    if (n_tokens > room) {
        LOGE("prompt truncated in native: %d -> %d tokens (Kotlin limit не совпал)",
             n_tokens, room);
        tokens.erase(tokens.begin(), tokens.begin() + (n_tokens - room));
        n_tokens = room;
    }

    // Новый запрос — чистое состояние (KV-кэш предыдущего разговора не нужен).
    llama_memory_clear(llama_get_memory(session->ctx), true);

    // --- prefill ---
    const int64_t t_prefill_start = llama_time_us();
    llama_batch batch = llama_batch_get_one(tokens.data(), n_tokens);
    if (llama_decode(session->ctx, batch) != 0) {
        LOGE("llama_decode (prefill) failed: n_tokens=%d n_batch=%u",
             n_tokens, llama_n_batch(session->ctx));
        return -1;
    }
    const int64_t t_prefill_us = llama_time_us() - t_prefill_start;

    // --- сэмплер: top_k -> top_p -> temperature -> распределение ---
    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    sparams.no_perf = true;
    llama_sampler *smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_penalties(
        llama_vocab_n_tokens(session->vocab), 64, repeat_penalty, 0.0f, 0.0f));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(top_p, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    // Неполный UTF-8 хвост между токенами (см. utf8_complete_prefix).
    std::string carry;
    const int64_t t_decode_start = llama_time_us();

    int generated = 0;
    for (int i = 0; i < max_tokens; ++i) {
        if (session->cancel.load()) { generated = -1; break; }

        llama_token token = llama_sampler_sample(smpl, session->ctx, -1);
        if (llama_vocab_is_eog(session->vocab, token)) break;

        char piece[256];
        int n = llama_token_to_piece(session->vocab, token, piece, sizeof(piece), 0,
                                     /*special=*/false);
        if (n > 0) {
            carry.append(piece, static_cast<size_t>(n));
            const size_t complete = utf8_complete_prefix(carry);
            if (complete > 0) {
                emit_token(env, callback, carry.substr(0, complete));
                carry.erase(0, complete);
            }
        }
        llama_sampler_accept(smpl, token);
        ++generated;

        llama_batch next = llama_batch_get_one(&token, 1);
        if (llama_decode(session->ctx, next) != 0) {
            LOGE("llama_decode (step %d) failed", i);
            break;
        }
    }
    // Хвост, который не удалось завершить (обрыв по лимиту токенов).
    if (!carry.empty()) emit_token(env, callback, carry);

    const int64_t t_decode_us = llama_time_us() - t_decode_start;
    if (generated > 0) {
        const double prefill_tps = t_prefill_us > 0 ? n_tokens * 1e6 / t_prefill_us : 0.0;
        const double decode_tps = t_decode_us > 0 ? generated * 1e6 / t_decode_us : 0.0;
        LOGI("perf: prompt=%d tokens, prefill=%.0f tok/s, decode=%.1f tok/s, gen=%d",
             n_tokens, prefill_tps, decode_tps, generated);
    }

    llama_sampler_free(smpl);
    return generated;
}

}  // extern "C"
