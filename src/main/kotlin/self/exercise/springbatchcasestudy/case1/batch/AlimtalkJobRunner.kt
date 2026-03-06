package self.exercise.springbatchcasestudy.case1.batch

import org.springframework.batch.core.Job
import org.springframework.batch.core.JobParametersBuilder
import org.springframework.batch.core.launch.JobLauncher
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.core.annotation.Order
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.time.LocalDateTime

/**
 * 앱 시작 시 alimtalkJob 실행
 * - DataInitializer(@Order(1)) 이후 실행되도록 @Order(2)
 * - 매 실행 전 notification 테이블을 초기화해 항상 새로 실행
 * - JobParameter에 timestamp 를 사용해 JobInstance 중복 방지
 *
 * 기본값: 활성화 (app.batch.case1.v1.enabled=true)
 * v1을 비활성화하려면 application.yml에서 app.batch.case1.v1.enabled=false 로 변경한다.
 */
@ConditionalOnProperty(name = ["app.batch.case1.v1.enabled"], havingValue = "true", matchIfMissing = true)
@Order(2)
@Component
class AlimtalkJobRunner(
    private val jobLauncher: JobLauncher,
    private val alimtalkJob: Job,
    private val jdbcTemplate: JdbcTemplate,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        println("[AlimtalkJobRunner] notification 테이블 초기화")
        jdbcTemplate.execute("DELETE FROM notification")

        val jobParameters = JobParametersBuilder()
            .addLocalDateTime("runAt", LocalDateTime.now())
            .toJobParameters()

        println("[AlimtalkJobRunner] Job 시작: $jobParameters")
        val execution = jobLauncher.run(alimtalkJob, jobParameters)
        println("[AlimtalkJobRunner] Job 종료: ${execution.status}")
    }
}
