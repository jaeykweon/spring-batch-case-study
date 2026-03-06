package self.exercise.springbatchcasestudy.case1.v2.batch

import org.springframework.stereotype.Component
import java.util.concurrent.atomic.AtomicLong

/**
 * Step 2 발송 실패율 모니터
 *
 * 청크가 처리될 때마다 record()로 발송 결과를 누적하고,
 * failureRate()로 현재까지의 실패율을 반환한다.
 *
 * 배치 Step 시작 시 reset()을 호출해 이전 실행 데이터를 초기화한다.
 */
@Component
class FailureRateMonitor {
    private val totalCount = AtomicLong(0)
    private val failureCount = AtomicLong(0)

    fun reset() {
        totalCount.set(0)
        failureCount.set(0)
    }

    fun record(total: Int, failed: Int) {
        totalCount.addAndGet(total.toLong())
        failureCount.addAndGet(failed.toLong())
    }

    fun failureRate(): Double {
        val total = totalCount.get()
        return if (total == 0L) 0.0 else failureCount.get().toDouble() / total
    }

    fun summary(): String = "총 ${totalCount.get()}건 중 ${failureCount.get()}건 실패 (실패율 ${"%.2f".format(failureRate() * 100)}%)"
}
