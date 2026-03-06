package self.exercise.springbatchcasestudy.case1.v2.batch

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
 * v2 Job 실행 Runner
 *
 * 기본값: 비활성화 (app.batch.case1.v2.enabled=false)
 * v2만 실행하려면 application.yml에서 app.batch.case1.v2.enabled=true 로 변경한다.
 *
 * @Order(3): Legacy AlimtalkJobRunner(@Order(2)) 이후에 실행된다.
 * Legacy와 함께 실행하면 두 Job의 결과를 BATCH_JOB_EXECUTION으로 비교할 수 있다.
 */
@ConditionalOnProperty(name = ["app.batch.case1.v2.enabled"], havingValue = "true")
@Order(3)
@Component
class V2AlimtalkJobRunner(
    private val jobLauncher: JobLauncher,
    private val v2AlimtalkJob: Job,
    private val jdbcTemplate: JdbcTemplate,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        println("[V2AlimtalkJobRunner] notification 테이블 초기화")
        jdbcTemplate.execute("DELETE FROM notification")

        val jobParameters = JobParametersBuilder()
            .addLocalDateTime("runAt", LocalDateTime.now())
            .toJobParameters()

        println("[V2AlimtalkJobRunner] Job 시작 (Partitioning + Rate Limiter): $jobParameters")
        val execution = jobLauncher.run(v2AlimtalkJob, jobParameters)
        println("[V2AlimtalkJobRunner] Job 종료: ${execution.status}")
    }
}
