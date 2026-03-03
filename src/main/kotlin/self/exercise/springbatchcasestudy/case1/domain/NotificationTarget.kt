package self.exercise.springbatchcasestudy.case1.domain

data class NotificationTarget(
    val id: Long,
    val name: String,
    val phone: String,
    val templateCode: String,
    val templateVariable: String?,
)
