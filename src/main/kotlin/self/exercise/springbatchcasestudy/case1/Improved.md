# Improved: 병렬 처리 + TPS 제한 + 장애 대응

## 기존 문제점 정리

1. 순차 처리로 인한 대용량 처리 시간 비대
2. API 서버 장애 시 서킷 브레이커가 없다

## 기존 문제점 1. 순차 처리로 인한 대용량 처리 시간 비대

Legacy는 단일 스레드로 청크를 순차 처리한다.
알림톡 발송은 외부 API 응답을 기다리는 **I/O 바운드 작업**이므로,
스레드 하나가 100ms를 기다리는 동안 다른 작업을 전혀 하지 못한다.

```
단일 스레드: [대기 100ms] → [대기 100ms] → [대기 100ms] → ...
```

100만건 기준 **약 27.8시간** 소요 — 실무에서 수용하기 어려운 수치다.

### TPS 한도 활용률 문제

알림톡 API의 TPS 한도는 200이지만, Legacy는 단일 스레드이므로 이론적으로 초당 10건밖에 처리하지 못한다.

```
1 스레드, API 응답 100ms → 1,000ms / 100ms = 10 TPS
TPS 한도 활용률 = 10 / 200 = 5%
```

병렬화를 통해 TPS를 높여야 하지만, TPS 한도(200)를 초과하면 API에서 **HTTP 429 (Too Many Requests)** 를 반환한다.
따라서 병렬화와 동시에 TPS 제어도 함께 설계해야 한다.

---

## 기존 문제점 2. API 서버 장애 시 서킷 브레이커가 없다

알림톡 API 서버에 장애가 발생하면 호출이 대량으로 실패하거나 타임아웃이 발생한다.
Legacy에는 이를 감지해 조기에 중단하는 장치가 없으므로 다음 문제가 생긴다.

**불필요한 자원 낭비**

장애 상태인 서버에 계속 요청을 보내며 타임아웃을 기다린다.
100만건을 처리하는 동안 타임아웃이 연속 발생하면 전체 소요 시간이 크게 늘어난다.

**장애 서버 부하 가중**

이미 과부하 상태인 API 서버에 배치가 지속적으로 요청을 보내면 서버 회복을 오히려 방해한다.

**장애 인지 지연**

중단 없이 계속 실행되므로 운영자가 장애 상황을 늦게 인지하게 된다.

---

## 해결 방법 탐색

200 TPS 라는 상한선이 걸려있기 때문에, 여러 인스턴스로 나눠서 작업을 하는 것은 크게 의미가 없음

추후 TPS 상한이 커질 수 있지만, 그것까지 고려해서 멀티 인스턴스로 하는 것은 오버 엔지니어링이라 판단

따라서 동시 호출 + 초당 호출 제한으로 선택

---

## Rate Limiter 방식 비교

Rate Limiter를 구현하는 알고리즘은 크게 세 가지다. 모두 "초당 N건"을 제한하지만 **burst(순간 집중 호출)를 어떻게 처리하느냐**에서 차이가 난다.

### 고정 윈도우 (Fixed Window)

1초 단위 윈도우 안에서 호출 수를 카운트한다.
윈도우가 초기화되는 순간 모든 토큰이 한꺼번에 허용되므로 **윈도우 경계에서 burst가 발생**할 수 있다.

```
윈도우 1 (0~999ms):  199번 사용 → 999ms에 1번 더 허용 (200건 소진)
윈도우 2 (1000ms~): 즉시 200건 허용

→ 999ms ~ 1001ms 사이 2ms 동안 최대 201건 호출 가능
```

Resilience4j의 `RateLimiter`가 이 방식을 사용한다 (`limitForPeriod` / `limitRefreshPeriod`).
구현이 단순하지만 경계 burst로 인해 API 서버가 순간적으로 한도를 초과하는 요청을 받을 수 있다.

### 토큰 버킷 (Token Bucket)

일정 속도로 토큰이 충전되고, 호출할 때마다 토큰을 소비한다.
사용하지 않은 토큰은 **버킷 용량만큼 누적**되므로 유휴 시간 이후 burst가 허용된다.

```
유휴 2초 → 토큰 400개 누적 (버킷 용량 이내)
→ 즉시 400건 연속 호출 가능
```

Guava `RateLimiter.create(200.0)`이 이 방식(`SmoothBursty`)을 사용하며,
기본값으로 최대 1초치(200개) 토큰이 누적된다.

### 평탄화 (Leaky Bucket / Smooth)

호출 간격을 고정해 **burst 없이 균등하게 분배**한다.
200 TPS라면 호출 간격이 정확히 5ms로 유지된다.

```
0ms:   호출 허용
5ms:   호출 허용
10ms:  호출 허용
...
유휴 2초 후에도 즉시 1건만 허용, 그다음은 5ms 후
```

Guava의 `SmoothWarmingUp` 모드가 이 방식에 가깝다.
burst가 전혀 없어 API TPS 준수에 가장 안전하지만, 짧은 유휴 이후 처리량 회복이 느릴 수 있다.

---

### 비교 요약

| | 고정 윈도우 | 토큰 버킷 | 평탄화 |
|---|---|---|---|
| 대표 구현 | Resilience4j | Guava (SmoothBursty) | Guava (SmoothWarmingUp) |
| 윈도우 경계 burst | **있음** | 없음 | 없음 |
| 유휴 후 burst | **있음** | **있음** (누적 토큰만큼) | 없음 |
| TPS 준수 안정성 | 낮음 | 중간 | 높음 |
| 유휴 후 회복 속도 | 즉시 | 즉시 (누적분) | 느림 |

### 이 케이스에서의 선택

배치 처리는 특성상 청크 간 유휴 시간이 짧고 (DB 커밋 정도), 연속해서 처리하는 구조다.
유휴 시간이 거의 없으므로 토큰 버킷에서 허용하는 burst(누적 토큰)가 실제로 발생할 가능성이 낮다.

평탄화가 가장 안전하지만 배치 환경에서는 토큰 버킷도 사실상 평탄화에 가깝게 동작하며,
Guava `SmoothBursty`는 API가 일시적 burst를 허용하는 경우 처리량 회복에도 유리하다.

---

## 문제 1 해결: CompletableFuture + Rate Limiter

### 동작 방식

Processor에서 Rate Limiter 토큰을 획득한 뒤 API 호출을 `CompletableFuture`로 제출하고 즉시 반환한다.
Writer에서 청크 내 모든 Future의 결과를 수집해 일괄 업데이트한다.

```
청크(100개) 처리 흐름:

Processor
  item1 → [Rate Limiter 토큰 획득] → CompletableFuture 제출 → Future 반환 (즉시)
  item2 → [Rate Limiter 토큰 획득] → CompletableFuture 제출 → Future 반환 (즉시)
  ...
  item100 → ...

Writer
  [Future1 결과 수집] [Future2 결과 수집] ... → 일괄 DB UPDATE
```

Rate Limiter가 200 TPS(= 5ms 간격)로 토큰을 발급하므로, API 응답 시간 100ms 기준으로
매 순간 약 20개의 호출이 동시에 진행 중인 상태가 유지된다.

```
in-flight 호출 수 = '응답 시간 / 발급 간격' = '100ms / 5ms' = 20개
```

### Rate Limiter가 기존 문제를 해결하는 방식

청크 내 병렬 호출(방법 1)의 문제는 **청크 크기 = 동시 호출 수 = TPS 제어 수단**으로 결합되는 것이었다.
Rate Limiter를 추가하면 TPS는 Rate Limiter가 제어하므로 청크 크기를 DB 커밋 단위로 독립적으로 설정할 수 있다.

| | Rate Limiter 없는 청크 내 병렬 | Rate Limiter + CompletableFuture |
|---|---|---|
| TPS 제어 | 청크 크기로 간접 제어 | Rate Limiter로 직접 제어 |
| 청크 크기 역할 | TPS + DB 커밋 단위 (결합) | DB 커밋 단위만 담당 (분리) |

### 타임아웃 처리

타임아웃(0.01%)이 발생하면 해당 Future가 `FAILED`로 처리되고, 청크 내 다른 항목은 정상 완료된다.
Writer는 전체 Future를 순서대로 수집하므로 타임아웃 Future를 기다리는 동안 다른 Future의 결과는 이미 메모리에 준비되어 있다.

타임아웃 건은 기존 Step 3(재발송)에서 처리한다.

> **주의**: 타임아웃이 발생한 Future를 기다리는 동안 해당 청크의 커밋이 지연된다.
> 이 시간 동안 Rate Limiter는 다음 청크의 토큰을 발급하지 않으므로 처리량이 일시적으로 낮아진다.
> 0.01% 확률이므로 전체 소요 시간에 미치는 영향은 미미하다.

---

## 문제 2 해결: 실패율 감시 + Job 중단

배치 처리에서 완전한 서킷 브레이커(open / half-open / closed 상태 전환)를 구현하는 것은 복잡하고,
잠시 후 자동 재시도하는 패턴이 배치 성격과 맞지 않는다.

대신 **실패율이 임계치(30%)를 초과하면 Job을 즉시 중단하고 알림을 발송**하는 방식을 선택한다.
서버 장애가 해소된 뒤 Job을 수동으로 재실행하면 중단 시점부터 이어서 처리된다.

### 동작 방식

```
청크 처리 흐름:

Writer → DB 업데이트 → FailureRateMonitor.record(total, failed)
                         ↓ (트랜잭션 커밋)
ChunkListener.afterChunk() → 실패율 확인
  → 30% 이하: 계속 진행
  → 30% 초과: FailureRateExceededException → Job 중단
                         ↓
StepExecutionListener.afterStep() → AlertSender.send()
```

### 청크 커밋 이후 실패율 확인

실패율 확인을 `afterChunk()`(청크 트랜잭션 커밋 이후)에서 수행하는 이유는
예외를 던지더라도 이미 커밋된 발송 결과(FAILED 상태)가 DB에 보존되기 때문이다.

Writer에서 예외를 던지면 해당 청크가 롤백되어 발송 결과가 유실되므로 사용하지 않는다.

---

## 플로우

```
앱 시작
  │
  ├─ [DataInitializer] notification_target 데이터 초기화 (최초 1회)
  │
  └─ [V2AlimtalkJobRunner] notification 테이블 초기화 → Job 실행
        │
        ├─ Step 1. createNotificationListStep (목록 생성) — Legacy와 동일
        │     notification_target READ
        │       → Notification(PENDING) 생성
        │         → notification INSERT
        │
        ├─ Step 2. v2SendAlimtalkStep (알림톡 발송)
        │     [V2SendStepListener.beforeStep] FailureRateMonitor 초기화
        │     │
        │     └─ 청크(100개) 반복
        │           │
        │           ├─ Processor (아이템마다)
        │           │     [Rate Limiter 토큰 획득 (200 TPS)]
        │           │       → CompletableFuture 제출 (스레드풀에서 비동기 API 호출)
        │           │         → Future 즉시 반환
        │           │
        │           ├─ Writer (청크 단위)
        │           │     [Future 결과 수집] (타임아웃 건은 최대 1분 대기 후 FAILED 완료)
        │           │       → notification UPDATE (SUCCESS / FAILED)
        │           │         → FailureRateMonitor.record(total, failed)
        │           │           (트랜잭션 커밋)
        │           │
        │           └─ [V2SendStepListener.afterChunk]
        │                 실패율 ≤ 30%: 다음 청크 계속 진행
        │                 실패율 > 30%: FailureRateExceededException → Job 중단
        │                                 ↓
        │                 [V2SendStepListener.afterStep] AlertSender.send() → 운영자 알림
        │
        └─ Step 3. v2RetryFailedAlimtalkStep (실패 재발송) — 동기 처리
              notification(FAILED) READ
                → [Rate Limiter 토큰 획득] → 동기 API 호출
                  → notification UPDATE (SUCCESS / FAILED)
```

## 예상 소요 시간

> API 호출 시간(100ms)과 TPS 한도(200)만 고려한 이론적 수치이며, DB I/O 및 네트워크 오버헤드는 제외한다.

| | Legacy | Improved |
|---|---|---|
| 처리 방식 | 단일 스레드 순차 | CompletableFuture + Rate Limiter |
| TPS | 10 | 200 (한도) |
| 100만건 소요 시간 | ≈ 27.8시간 | ≈ 83분 |
| 장애 감지 | 없음 | 실패율 30% 초과 시 Job 중단 + 알림 |
