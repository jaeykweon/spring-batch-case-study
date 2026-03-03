package self.exercise.springbatchcasestudy.case1.service

import java.time.LocalDateTime

data class AlimtalkResponse(
    val success: Boolean,
    val messageId: String? = null,
    val sentAt: LocalDateTime? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
)
