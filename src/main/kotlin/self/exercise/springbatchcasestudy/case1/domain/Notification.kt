package self.exercise.springbatchcasestudy.case1.domain

import java.time.LocalDateTime

data class Notification(
    val id: Long = 0,
    val targetId: Long,
    val name: String,
    val phone: String,
    val message: String,
    val status: String = NotificationStatus.PENDING.name,
    val createdAt: LocalDateTime = LocalDateTime.now(),
    val sentAt: LocalDateTime? = null,
    val errorMessage: String? = null,
)

enum class NotificationStatus {
    PENDING, SUCCESS, FAILED
}
