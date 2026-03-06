package self.exercise.springbatchcasestudy.case1.v2.batch

import org.springframework.batch.core.ChunkListener
import org.springframework.batch.core.ExitStatus
import org.springframework.batch.core.StepExecution
import org.springframework.batch.core.StepExecutionListener
import org.springframework.batch.core.scope.context.ChunkContext
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import self.exercise.springbatchcasestudy.case1.v2.service.AlertSender

/**
 * Step 2 발송 실패율 감시 리스너
 *
 * StepExecutionListener: Step 시작 시 모니터 초기화, Step 종료 시 알림 발송
 * ChunkListener: 청크 커밋 직후 실패율을 확인해 임계치 초과 시 예외를 던져 Job을 중단한다.
 *
 * afterChunk()는 청크 트랜잭션 커밋 이후에 실행되므로,
 * 예외를 던지더라도 이미 커밋된 발송 결과(FAILED 상태)는 DB에 보존된다.
 */
@Component
class V2SendStepListener(
    private val failureRateMonitor: FailureRateMonitor,
    private val alertSender: AlertSender,
    @Value("\${app.batch.case1.v2.failure-rate-threshold:0.3}") private val threshold: Double,
) : StepExecutionListener, ChunkListener {

    override fun beforeStep(stepExecution: StepExecution) {
        failureRateMonitor.reset()
    }

    override fun afterChunk(context: ChunkContext) {
        val rate = failureRateMonitor.failureRate()
        if (rate > threshold) {
            throw FailureRateExceededException(
                "발송 실패율(${"%,.1f".format(rate * 100)}%)이 임계치(${"%,.0f".format(threshold * 100)}%)를 초과했습니다. ${failureRateMonitor.summary()}"
            )
        }
    }

    override fun afterStep(stepExecution: StepExecution): ExitStatus {
        val failed = stepExecution.failureExceptions
            .any { it is FailureRateExceededException }

        if (failed) {
            alertSender.send("알림톡 발송 Step 중단: ${failureRateMonitor.summary()}")
        }
        return stepExecution.exitStatus
    }
}
