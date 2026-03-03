# Spring Batch 메타 테이블 설명

Spring Batch는 Job 실행 이력, 상태, 컨텍스트를 추적하기 위해 6개의 메타 테이블과 3개의 시퀀스 테이블을 사용한다.
`spring.batch.jdbc.initialize-schema=always` 설정 시 앱 시작 때 자동으로 생성된다.

---

## 테이블 관계도

```
BATCH_JOB_INSTANCE (1)
    └── BATCH_JOB_EXECUTION (N)
            ├── BATCH_JOB_EXECUTION_PARAMS (N)
            ├── BATCH_JOB_EXECUTION_CONTEXT (1)
            └── BATCH_STEP_EXECUTION (N)
                    └── BATCH_STEP_EXECUTION_CONTEXT (1)
```

---

## 1. BATCH_JOB_INSTANCE

**역할**: Job의 논리적 실행 단위. 같은 Job이라도 파라미터가 다르면 별도의 Instance가 생성된다.

Spring Batch는 `JobName + JobParameters`의 조합으로 중복 실행을 방지한다.
동일한 파라미터로 다시 실행하면 `JobInstanceAlreadyCompleteException`이 발생한다.

| 컬럼 | 설명 |
|---|---|
| `JOB_INSTANCE_ID` | PK. Instance 고유 식별자 |
| `VERSION` | 낙관적 락(Optimistic Lock)용 버전 번호 |
| `JOB_NAME` | `@Bean fun alimtalkJob()` 에서 지정한 Job 이름 |
| `JOB_KEY` | JobParameters를 직렬화한 MD5 해시값. `JOB_NAME + JOB_KEY`가 유일해야 한다 |

---

## 2. BATCH_JOB_EXECUTION

**역할**: Job의 실제 실행 한 번을 기록한다. 하나의 Instance에 여러 번 실행(Execution)이 붙을 수 있다.
(최초 실행 1회 + 실패 후 재시작 N회)

| 컬럼 | 설명 |
|---|---|
| `JOB_EXECUTION_ID` | PK. Execution 고유 식별자 |
| `VERSION` | 낙관적 락용 버전 번호 |
| `JOB_INSTANCE_ID` | FK → BATCH_JOB_INSTANCE |
| `CREATE_TIME` | Execution 객체가 생성된 시각 |
| `START_TIME` | Job이 실제로 시작된 시각 |
| `END_TIME` | Job이 종료된 시각 (성공/실패 무관) |
| `STATUS` | 실행 상태. 아래 BatchStatus 참고 |
| `EXIT_CODE` | 종료 코드 (`COMPLETED`, `FAILED` 등). 외부 시스템 연동에 사용 |
| `EXIT_MESSAGE` | 종료 메시지. 실패 시 스택 트레이스가 저장됨 |
| `LAST_UPDATED` | 마지막으로 업데이트된 시각 |

**BatchStatus 값**

| 값 | 의미 |
|---|---|
| `STARTING` | 시작 중 |
| `STARTED` | 실행 중 |
| `STOPPING` | 중단 중 |
| `STOPPED` | 중단됨 (재시작 가능) |
| `COMPLETED` | 정상 완료 |
| `FAILED` | 실패 (재시작 가능) |
| `ABANDONED` | 포기됨 (재시작 불가) |

---

## 3. BATCH_JOB_EXECUTION_PARAMS

**역할**: Job 실행 시 전달된 JobParameters를 저장한다.
이 파라미터로 JobInstance를 식별하므로, 재실행 여부를 판단하는 기준이 된다.

이 케이스 스터디에서는 `AlimtalkJobRunner`에서 `runAt = LocalDateTime.now()`를 파라미터로 넘기므로
매 실행마다 새로운 JobInstance가 생성된다.

| 컬럼 | 설명 |
|---|---|
| `JOB_EXECUTION_ID` | FK → BATCH_JOB_EXECUTION |
| `PARAMETER_NAME` | 파라미터 이름 (예: `runAt`) |
| `PARAMETER_TYPE` | 파라미터 타입 (예: `java.time.LocalDateTime`) |
| `PARAMETER_VALUE` | 파라미터 값 |
| `IDENTIFYING` | `Y` 이면 JobInstance 식별에 사용, `N` 이면 단순 메타정보 |

---

## 4. BATCH_JOB_EXECUTION_CONTEXT

**역할**: Job 수준의 실행 컨텍스트(ExecutionContext)를 직렬화해 저장한다.
Step 간 데이터를 공유하거나, 재시작 시 이전 상태를 복원할 때 사용한다.

| 컬럼 | 설명 |
|---|---|
| `JOB_EXECUTION_ID` | PK이자 FK → BATCH_JOB_EXECUTION |
| `SHORT_CONTEXT` | 컨텍스트 직렬화 문자열 (255자 이하일 때) |
| `SERIALIZED_CONTEXT` | 컨텍스트 직렬화 문자열 (255자 초과 시 여기에 저장) |

---

## 5. BATCH_STEP_EXECUTION

**역할**: Step의 실제 실행 한 번을 기록한다. 청크 처리 통계가 여기에 누적된다.
실패 후 재시작 시 이 테이블을 참조해 어디서부터 재개할지 판단한다.

| 컬럼 | 설명 |
|---|---|
| `STEP_EXECUTION_ID` | PK |
| `VERSION` | 낙관적 락용 버전 번호. 청크 커밋마다 증가 |
| `STEP_NAME` | Step 이름 (예: `createNotificationListStep`) |
| `JOB_EXECUTION_ID` | FK → BATCH_JOB_EXECUTION |
| `CREATE_TIME` | StepExecution 생성 시각 |
| `START_TIME` | Step 시작 시각 |
| `END_TIME` | Step 종료 시각 |
| `STATUS` | BatchStatus (Job과 동일한 값) |
| `COMMIT_COUNT` | 트랜잭션 커밋 횟수. `전체 아이템 수 / chunk-size` |
| `READ_COUNT` | Reader가 읽은 아이템 총 수 |
| `FILTER_COUNT` | Processor가 `null`을 반환해 걸러진 아이템 수 |
| `WRITE_COUNT` | Writer가 쓴 아이템 총 수 |
| `READ_SKIP_COUNT` | 읽기 단계에서 Skip된 아이템 수 |
| `WRITE_SKIP_COUNT` | 쓰기 단계에서 Skip된 아이템 수 |
| `PROCESS_SKIP_COUNT` | 처리 단계에서 Skip된 아이템 수 |
| `ROLLBACK_COUNT` | 롤백 횟수. retry 설정 시 증가 |
| `EXIT_CODE` | 종료 코드 |
| `EXIT_MESSAGE` | 종료 메시지. 실패 시 스택 트레이스 포함 |
| `LAST_UPDATED` | 마지막 업데이트 시각. 청크 커밋마다 갱신 |

---

## 6. BATCH_STEP_EXECUTION_CONTEXT

**역할**: Step 수준의 ExecutionContext를 저장한다.
청크 기반 재시작 시 마지막으로 처리한 위치(read offset 등)를 여기서 복원한다.

| 컬럼 | 설명 |
|---|---|
| `STEP_EXECUTION_ID` | PK이자 FK → BATCH_STEP_EXECUTION |
| `SHORT_CONTEXT` | 컨텍스트 직렬화 문자열 (255자 이하) |
| `SERIALIZED_CONTEXT` | 컨텍스트 직렬화 문자열 (255자 초과 시) |

---

## 7. 시퀀스 테이블

PK 자동 채번을 위한 테이블. DB 종류에 따라 시퀀스 객체(Oracle, PostgreSQL) 또는 별도 테이블(MySQL)로 구현된다.

| 테이블 | 채번 대상 |
|---|---|
| `BATCH_JOB_SEQ` | `BATCH_JOB_INSTANCE.JOB_INSTANCE_ID` |
| `BATCH_JOB_EXECUTION_SEQ` | `BATCH_JOB_EXECUTION.JOB_EXECUTION_ID` |
| `BATCH_STEP_EXECUTION_SEQ` | `BATCH_STEP_EXECUTION.STEP_EXECUTION_ID` |

---

## 실행 흐름과 테이블 변화

```
JobLauncher.run(job, params) 호출
  │
  ├─ BATCH_JOB_INSTANCE 조회 (JOB_NAME + JOB_KEY)
  │     └─ 없으면 신규 INSERT
  │
  ├─ BATCH_JOB_EXECUTION INSERT  (STATUS = STARTING)
  ├─ BATCH_JOB_EXECUTION_PARAMS INSERT
  ├─ BATCH_JOB_EXECUTION_CONTEXT INSERT
  │
  ├─ Step 실행마다
  │     ├─ BATCH_STEP_EXECUTION INSERT  (STATUS = STARTING)
  │     ├─ BATCH_STEP_EXECUTION_CONTEXT INSERT
  │     │
  │     └─ 청크 커밋마다
  │           ├─ BATCH_STEP_EXECUTION UPDATE  (READ_COUNT, WRITE_COUNT 등 누적)
  │           └─ BATCH_STEP_EXECUTION_CONTEXT UPDATE  (재시작 위치 저장)
  │
  └─ Job 종료
        ├─ BATCH_JOB_EXECUTION UPDATE  (STATUS = COMPLETED / FAILED)
        └─ BATCH_JOB_EXECUTION_CONTEXT UPDATE
```

---

## initialize-schema 옵션별 동작

| 값 | 동작 |
|---|---|
| `always` | 앱 시작 시 DROP 후 재생성. Job 이력이 매번 초기화됨 |
| `never` | 테이블을 건드리지 않음. 테이블이 없으면 오류 발생 |
| `embedded` | H2 같은 내장 DB일 때만 자동 생성 |

> 재시작(Restart) 동작을 테스트하려면 `never`로 설정하고 테이블을 미리 생성해두어야 한다.
