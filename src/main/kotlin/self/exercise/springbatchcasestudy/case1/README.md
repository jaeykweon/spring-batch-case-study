# Case 1: 알림톡 대량 전송

## 시나리오

외부 알림톡 API를 통해 대량의 알림을 발송하는 배치 작업

데이터 양이 많아져 개선이 필요한 시나리오

> **제한 사항**
> - 외부 API 응답 지연: **100ms**
> - 외부 API 타임아웃: **1분** (0.01% 확률로 발생)
> - 발송 대상: **10,000건** (테스트 시간을 위해 작게 설정, 실제 규모는 100만건으로 계산)
> - 외부 api에서 멱등키를 지원하지 않음


## 사용방법 및 문서

실행하려는 버전 enabled: true 설정
(둘 다 true 시 v1 끝나고 v2 실행 됨)

```yaml
app:
  batch:
    case1:
      v1:
        enabled: false
      v2:
        enabled: true  
```

**레거시 문서: [Legacy.md](Legacy.md) ↗️**

**개선 문서: [Improve.md](Improve.md) ↗️️**


---

## 데이터 모델

### notification_target (알림 대상자)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `id` | BIGINT | PK |
| `name` | VARCHAR(100) | 이름 |
| `phone` | VARCHAR(20) | 전화번호 |
| `template_code` | VARCHAR(50) | 알림톡 템플릿 코드 |
| `template_variable` | VARCHAR(500) | 템플릿 변수 |

### notification (발송 내역)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| `id` | BIGINT | PK |
| `target_id` | BIGINT | notification_target.id |
| `name` | VARCHAR(100) | 이름 (발송 시점 스냅샷) |
| `phone` | VARCHAR(20) | 전화번호 (발송 시점 스냅샷) |
| `message` | VARCHAR(500) | 실제 발송 메시지 |
| `status` | VARCHAR(20) | `PENDING` / `SUCCESS` / `FAILED` |
| `created_at` | DATETIME(6) | 목록 생성 시각 |
| `sent_at` | DATETIME(6) | 발송 완료 시각 |
| `error_message` | VARCHAR(500) | 실패 사유 |

---

## 결과 확인

```sql
-- 발송 상태별 건수
SELECT status, COUNT(*) FROM notification GROUP BY status;

-- Job 실행 이력
SELECT * FROM BATCH_JOB_EXECUTION ORDER BY START_TIME DESC LIMIT 5;

-- Step 처리 통계 (READ_COUNT, WRITE_COUNT, COMMIT_COUNT 등)
SELECT * FROM BATCH_STEP_EXECUTION ORDER BY START_TIME DESC LIMIT 10;
```
