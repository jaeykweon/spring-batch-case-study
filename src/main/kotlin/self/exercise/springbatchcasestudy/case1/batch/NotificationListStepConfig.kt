package self.exercise.springbatchcasestudy.case1.batch

import org.springframework.batch.core.Step
import org.springframework.batch.core.repository.JobRepository
import org.springframework.batch.core.step.builder.StepBuilder
import org.springframework.batch.item.ItemProcessor
import org.springframework.batch.item.database.JdbcBatchItemWriter
import org.springframework.batch.item.database.JdbcCursorItemReader
import org.springframework.batch.item.database.builder.JdbcBatchItemWriterBuilder
import org.springframework.batch.item.database.builder.JdbcCursorItemReaderBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.DataClassRowMapper
import org.springframework.transaction.PlatformTransactionManager
import self.exercise.springbatchcasestudy.case1.domain.Notification
import self.exercise.springbatchcasestudy.case1.domain.NotificationTarget
import java.time.LocalDateTime
import javax.sql.DataSource

/**
 * Step 1: 알림톡 발송 목록 생성
 *
 * notification_target 을 읽어 Notification(PENDING) 을 생성하고 notification 테이블에 저장한다.
 *
 * [Reader 선택 이유]
 * JdbcCursorItemReader: 단일 스레드에서 커서를 열어 순차 읽기 → 단순하고 효율적
 * 단, 멀티스레드 환경에서는 thread-safe 하지 않으므로
 * Stage 2 전환 시 JdbcPagingItemReader 로 교체 필요 (트레이드오프 비교 포인트)
 */
@Configuration
class NotificationListStepConfig(
    private val jobRepository: JobRepository,
    private val transactionManager: PlatformTransactionManager,
    private val dataSource: DataSource,
) {

    companion object {
        private const val CHUNK_SIZE = 100
    }

    @Bean
    fun createNotificationListStep(): Step =
        StepBuilder("createNotificationListStep", jobRepository)
            .chunk<NotificationTarget, Notification>(CHUNK_SIZE, transactionManager)
            .reader(notificationTargetReader())
            .processor(notificationTargetProcessor())
            .writer(notificationWriter())
            .build()

    @Bean
    fun notificationTargetReader(): JdbcCursorItemReader<NotificationTarget> =
        JdbcCursorItemReaderBuilder<NotificationTarget>()
            .name("notificationTargetReader")
            .dataSource(dataSource)
            .sql("SELECT id, name, phone, template_code, template_variable FROM notification_target")
            .rowMapper(DataClassRowMapper(NotificationTarget::class.java))
            .build()

    @Bean
    fun notificationTargetProcessor(): ItemProcessor<NotificationTarget, Notification> =
        ItemProcessor { target ->
            Notification(
                targetId = target.id,
                name = target.name,
                phone = target.phone,
                message = "[알림] ${target.name}님, ${target.templateVariable ?: ""}",
                createdAt = LocalDateTime.now(),
            )
        }

    @Bean
    fun notificationWriter(): JdbcBatchItemWriter<Notification> =
        JdbcBatchItemWriterBuilder<Notification>()
            .dataSource(dataSource)
            .sql(
                """
                INSERT INTO notification (target_id, name, phone, message, status, created_at)
                VALUES (:targetId, :name, :phone, :message, :status, :createdAt)
                """.trimIndent()
            )
            .beanMapped()
            .build()
}
