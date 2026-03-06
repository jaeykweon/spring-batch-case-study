# Legacy: 기본 단일 스레드 청크 처리

## 설명

기존에 

---

## 플로우

```
앱 시작
  │
  ├─ [DataInitializer] notification_target 데이터 초기화 (최초 1회)
  │
  └─ [AlimtalkJobRunner] notification 테이블 초기화 → Job 실행
        │
        ├─ Step 1. createNotificationListStep (목록 생성)
        │     notification_target READ
        │       → Notification(PENDING) 생성
        │         → notification INSERT
        │
        ├─ Step 2. sendAlimtalkStep (알림톡 발송)
        │     notification(PENDING) READ
        │       → 외부 API 호출
        │         → notification UPDATE (SUCCESS / FAILED)
        │
        └─ Step 3. retryFailedAlimtalkStep (실패 재발송)
              notification(FAILED) READ
                → 외부 API 재호출
                  → notification UPDATE (SUCCESS / FAILED)
```


## 컴포넌트 설명

### DataInitializer

`@Order(1)` — 앱 시작 시 가장 먼저 실행된다.
`notification_target` 테이블이 비어 있을 때만 10,000건의 테스트 데이터를 삽입한다.

### AlimtalkJobRunner

`@Order(2)` — DataInitializer 이후 실행된다.
매 실행 전 `notification` 테이블을 `DELETE` 로 초기화하고,
`runAt = LocalDateTime.now()` 를 JobParameter로 넘겨 Job을 실행한다.

> **JobParameter에 timestamp를 사용하는 이유**
> Spring Batch는 동일한 `JobName + JobParameter` 조합의 Job을 중복 실행하지 않는다.
> timestamp를 파라미터로 사용하면 매 실행마다 새로운 JobInstance가 생성된다.

### Step 1 — NotificationListStepConfig

| 항목 | 값 |
|---|---|
| Reader | `JdbcCursorItemReader<NotificationTarget>` |
| Processor | `NotificationTarget` → `Notification(PENDING)` 변환 |
| Writer | `JdbcBatchItemWriter` — notification INSERT |
| Chunk Size | 100 |

메시지는 `[알림] {이름}님, {template_variable}` 형식으로 조합된다.

> **JdbcCursorItemReader 선택 이유**
> 단일 스레드 환경에서는 DB 커서를 열어 순차적으로 읽는 방식이 단순하고 효율적이다.
> 단, thread-safe 하지 않으므로 Improved 전환 시 `JdbcPagingItemReader` 로 교체가 필요하다.

### Step 2 — sendAlimtalkStep

| 항목 | 값 |
|---|---|
| Reader | `JdbcCursorItemReader<Notification>` — `WHERE status = 'PENDING'` |
| Processor | 외부 API 호출 → SUCCESS / FAILED 상태 반환 |
| Writer | `JdbcBatchItemWriter` — notification UPDATE |
| Chunk Size | 100 |

Processor에서 예외가 발생하면 해당 건을 `FAILED`로 처리하고 다음 아이템으로 넘어간다.
예외가 배치 프레임워크로 전파되지 않으므로 Step 자체는 중단되지 않는다.

### Step 3 — AlimtalkRetryStepConfig

| 항목 | 값 |
|---|---|
| Reader | `JdbcCursorItemReader<Notification>` — `WHERE status = 'FAILED'` |
| Processor | `AlimtalkSendStepConfig.alimtalkProcessor` Bean 주입 (공유) |
| Writer | `AlimtalkSendStepConfig.notificationStatusWriter` Bean 주입 (공유) |
| Chunk Size | 100 |

Step 2 종료 후 `FAILED` 상태인 건을 모아 1회 재발송한다.
재발송에 성공하면 `SUCCESS` 로 업데이트되며, `error_message` 도 초기화된다.
재발송에도 실패하면 `FAILED` 상태와 오류 메시지가 갱신된다.

> **설계 선택: 개별 즉시 재시도 vs 일괄 후처리**
>
> 개별 즉시 재시도(`faultTolerant().retry()`)는 실패 시 해당 아이템을 청크 내에서 바로 재처리한다.
> 타임아웃(1분) 같은 느린 실패가 반복되면 다른 아이템 처리까지 지연시키는 문제가 있다.
>
> 일괄 후처리 방식은 타임아웃 건이 Step 2 처리 흐름을 막지 않고,
> 모든 정상 건을 먼저 발송한 뒤 실패 건만 따로 모아 재시도한다.

### AlimtalkClient (Mock)

실제 HTTP 호출 대신 아래 조건으로 동작을 시뮬레이션한다.

| 조건 | 동작 |
|---|---|
| 99.99% (정상) | 100ms 대기 후 성공 응답 반환 |
| 0.01% (타임아웃) | 1분(TIMEOUT) 대기 후 `AlimtalkApiException` 발생 |

실제 환경에서는 RestClient / WebClient 의 `readTimeout = TIMEOUT` 으로 타임아웃을 적용한다.

---

## 예상 소요 시간

> API 호출 시간(100ms)만 고려한 이론적 수치이며, DB I/O 및 네트워크 오버헤드는 제외한다.

| 단계 | 소요 시간                            |
|---|----------------------------------|
| Step 1 (목록 생성) | 수 초 이내                           |
| Step 2 (알림톡 발송) | 100ms × 10,000건 = **최소 16분 40초** |

실제 규모 (100만 건)시 -> `100ms × 1,000,000건 = 100,000초 ≈ 27.8시간`

---

