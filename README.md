# Spring Batch Case Study

스프링 배치 케이스 스터디

각 상황별 특정 이슈(처리량이 많아짐 등)가 발생을 가정하고, 레거시에서 성능 개선하는 프로젝트

case 1: 알림톡 대량 전송


## [CASE 1: 알림톡 대량 전송 (100만 건)](./src/main/kotlin/self/exercise/springbatchcasestudy/case1/README.md)

알림톡을 대량으로 전송하는 케이스

전송량이 많아져서 기존 로직으로는 하루가 넘는 시간이 걸리는 상황을 가정하고 개선

> 제한 사항: 알림톡 api는 초당 최대 200회의 요청이 가능하다고 가정

|                  | Legacy                                                                            | Improved                                                                              |
|------------------|-----------------------------------------------------------------------------------|---------------------------------------------------------------------------------------|
| 문서               | [Legacy.md](./src/main/kotlin/self/exercise/springbatchcasestudy/case1/Legacy.md) | [Improved.md](./src/main/kotlin/self/exercise/springbatchcasestudy/case1/Improved.md) |
| 처리 방식            | 단일 스레드 순차                                                                         | CompletableFuture + Rate Limiter                                                      |
| TPS              | 10                                                                                | 200 (한도)                                                                              |
| 1만건 소요 시간 (실측)   | ≈ 20분                                                                             | ≈ 3분                                                                                  |
| 100만건 소요 시간 (예측) | ≈ 27.8시간                                                                          | ≈ 83분                                                                                 |


