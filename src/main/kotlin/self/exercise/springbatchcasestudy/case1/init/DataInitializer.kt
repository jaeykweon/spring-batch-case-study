package self.exercise.springbatchcasestudy.case1.init

import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.core.annotation.Order
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

/**
 * notification_target 테이블에 테스트 데이터 초기화
 * - 비어 있을 때만 10000건 삽입
 */
@Order(1)
@Component
class DataInitializer(private val jdbcTemplate: JdbcTemplate) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        val count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notification_target", Int::class.java) ?: 0
        if (count > 0) {
            println("[DataInitializer] 알림 대상자 ${count}건 이미 존재, 초기화 생략")
            return
        }

        val sql = "INSERT INTO notification_target (name, phone, template_code, template_variable) VALUES (?, ?, ?, ?)"
        val batchArgs = (1..10000).map { i ->
            arrayOf<Any>(
                "사용자$i",
                "000-${(1000..9999).random()}-${(1000..9999).random()}",
                "ORDER_COMPLETE",
                "주문번호: ORDER-$i",
            )
        }
        jdbcTemplate.batchUpdate(sql, batchArgs)
        println("[DataInitializer] 알림 대상자 1000건 초기화 완료")
    }
}
