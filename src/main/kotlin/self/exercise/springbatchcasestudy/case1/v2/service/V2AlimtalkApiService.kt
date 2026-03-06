package self.exercise.springbatchcasestudy.case1.v2.service

import com.google.common.util.concurrent.RateLimiter
import org.springframework.beans.factory.annotation.Value
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import org.springframework.stereotype.Service
import self.exercise.springbatchcasestudy.case1.service.AlimtalkApiException
import self.exercise.springbatchcasestudy.case1.service.AlimtalkClient
import self.exercise.springbatchcasestudy.case1.service.AlimtalkResponse
import java.util.concurrent.CompletableFuture

/**
 * TPS 제한을 준수하는 알림톡 API 서비스
 *
 * sendAsync()는 호출 스레드(Processor)에서 Rate Limiter 토큰을 획득한 뒤
 * 실제 API 호출을 스레드 풀에 위임하고 Future를 반환한다.
 *
 * 토큰 획득을 호출 스레드에서 처리하므로 Future 제출 속도 자체가 Rate Limiter에 의해 제어된다.
 *
 *   200 TPS = 5ms 간격으로 Future 제출 → API 응답 100ms 동안 약 20개 동시 진행
 */
@Service
class V2AlimtalkApiService(
    private val alimtalkClient: AlimtalkClient,
    @Value("\${app.batch.case1.v2.tps-limit:200.0}") tpsLimit: Double,
    @Value("\${app.batch.case1.v2.thread-pool-size:30}") threadPoolSize: Int,
) {
    private val rateLimiter: RateLimiter = RateLimiter.create(tpsLimit)

    private val executor = ThreadPoolTaskExecutor().apply {
        corePoolSize = threadPoolSize
        maxPoolSize = threadPoolSize
        setWaitForTasksToCompleteOnShutdown(true)
        initialize()
    }

    /**
     * 비동기 발송 (Step 2 발송용)
     *
     * 호출 스레드에서 Rate Limiter 토큰을 획득한 뒤, 실제 호출은 스레드 풀에서 실행한다.
     * Future 내부에서는 예외를 던지지 않고 AlimtalkResponse로 반환한다.
     */
    fun sendAsync(phone: String, message: String): CompletableFuture<AlimtalkResponse> {
        rateLimiter.acquire()
        return CompletableFuture.supplyAsync(
            { alimtalkClient.send(phone, message) },
            executor,
        )
    }

    /**
     * 동기 발송 (Step 3 재발송용)
     *
     * 평상시 실패 건은 소량(0.01%)이지만, 알림톡 서버 장애 시 대량 실패가 발생할 수 있다.
     * 이 경우 Step 3의 재발송 건수가 급증하므로 sendAsync()와 동일한 Rate Limiter로 TPS를 제어한다.
     * Step 2와 Step 3가 같은 RateLimiter 인스턴스를 공유하므로 두 Step의 합산 TPS도 200을 초과하지 않는다.
     */
    fun send(phone: String, message: String): AlimtalkResponse {
        rateLimiter.acquire()
        val response = alimtalkClient.send(phone, message)
        if (!response.success) {
            throw AlimtalkApiException(
                "알림톡 발송 실패 (phone=$phone, code=${response.errorCode}: ${response.errorMessage})"
            )
        }
        return response
    }
}
