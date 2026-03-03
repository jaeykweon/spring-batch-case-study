package self.exercise.springbatchcasestudy.case1.service

import org.springframework.stereotype.Component
import java.time.Duration
import java.time.LocalDateTime
import java.util.*
import kotlin.random.Random

/**
 * 알림톡 외부 API 클라이언트 (Mock)
 *
 * 실제 환경에서는 RestClient / WebClient 등으로 HTTP 호출하며,
 * readTimeout = TIMEOUT 으로 1분 타임아웃을 적용한다.
 *
 * 시뮬레이션 조건
 * - 응답 지연: 100ms (정상)
 * - 타임아웃:  0.01% 확률로 TIMEOUT(1분) 만큼 지연 후 AlimtalkApiException 발생
 */
@Component
class AlimtalkClient {

    companion object {
        private val NORMAL_DELAY: Duration = Duration.ofMillis(100)
        val TIMEOUT: Duration = Duration.ofMinutes(1)
    }

    fun send(phone: String, message: String): AlimtalkResponse {
        if (Random.nextInt(10_000) < 1) { // 0.01% 타임아웃
            Thread.sleep(TIMEOUT.toMillis())
            throw AlimtalkApiException("알림톡 API 타임아웃 (phone=$phone, timeout=$TIMEOUT)")
        }

        Thread.sleep(NORMAL_DELAY.toMillis())

        return AlimtalkResponse(
            success = true,
            messageId = UUID.randomUUID().toString(),
            sentAt = LocalDateTime.now(),
        )
    }
}

class AlimtalkApiException(message: String) : RuntimeException(message)
