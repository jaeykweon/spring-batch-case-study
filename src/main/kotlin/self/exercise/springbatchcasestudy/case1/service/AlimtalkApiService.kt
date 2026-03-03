package self.exercise.springbatchcasestudy.case1.service

import org.springframework.stereotype.Service

@Service
class AlimtalkApiService(private val alimtalkClient: AlimtalkClient) {

    fun send(phone: String, message: String): AlimtalkResponse {
        val response = alimtalkClient.send(phone, message)

        if (!response.success) {
            throw AlimtalkApiException(
                "알림톡 발송 실패 (phone=$phone, code=${response.errorCode}: ${response.errorMessage})"
            )
        }

        return response
    }
}
