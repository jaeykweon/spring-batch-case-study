package self.exercise.springbatchcasestudy.case1.v2.service

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

interface AlertSender {
    fun send(message: String)
}

/**
 * 콘솔 로그로 알림을 출력하는 AlertSender 구현체
 *
 * 실제 운영에서는 Slack, PagerDuty 등 외부 시스템으로 교체한다.
 */
@Component
class LogAlertSender : AlertSender {
    private val log = LoggerFactory.getLogger(LogAlertSender::class.java)

    override fun send(message: String) {
        log.error("[ALERT] $message")
    }
}
