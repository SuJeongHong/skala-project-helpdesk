# SKALA HelpDesk AI

사내 규정(RAG), 주문·티켓 도구, 대화 메모리, 민감정보 차단, 승인 게이트, 감사 로그와 SSE를 하나의 Spring Boot 애플리케이션으로 묶은 종합 실습 프로젝트입니다.

## 전체 구조

```text
사용자 / Swagger / Web UI
          │
          ▼
ChatController ── REST 응답 / SSE 스트리밍
          │
          ▼
HelpDeskService ── 질문 분류 · 대화 ID · RAG/Tool 조합 · 폴백
    ├─ KnowledgeSearchService ── H2 knowledge_chunks 검색
    ├─ OrderTools             ── 주문 소유권 확인 후 상태 조회
    ├─ TicketTools            ── 교환·환불 요청 및 승인 대기
    └─ SpringAiChatGateway ── ChatClient
                              ├─ AuditAdvisor
                              ├─ SafetyAdvisor
                              ├─ MessageChatMemoryAdvisor
                              ├─ QuestionAnswerAdvisor
                              └─ TokenMeterAdvisor
```

문서 근거, 실시간 주문 데이터, 이전 대화 문맥을 `HelpDeskService`에서 하나의 요청 흐름으로 조합합니다. 외부 모델이나 임베딩 호출이 실패하면 H2에 저장된 청크를 이용한 검증 가능한 로컬 응답으로 전환합니다.

## 패키지 구조

```text
src/main/java/com/skala/helpdesk/
├─ web/       REST API, SSE, 요청·응답 경계
├─ chat/      상담 오케스트레이션, ChatClient 호출, 구조화 응답
├─ config/    AI·Advisor 조립, 설정, 데모 데이터 초기화
├─ rag/       문서 인제스트, 청크 저장, 검색, 출처 메타데이터
├─ tools/     주문 조회, 티켓 요청, 승인 처리와 소유권 검증
├─ memory/    사용자·세션 단위 대화 기록
├─ safety/    민감정보·프롬프트 공격 차단
├─ advisor/   감사, 안전, 토큰·지연 관찰
├─ audit/     채팅·도구 감사 이벤트
└─ eval/      골든 셋 품질 계약과 평가 결과
```

기존 Controller-Service-Repository 계층을 유지하고, AI 기능을 `chat`, `rag`, `tools`, `advisor`로 분리했습니다.

## Phase 1~8 구현

| Phase | 구현 내용 | 핵심 코드 |
|---|---|---|
| 1 | 설정 외부화와 ChatClient·Advisor 조립 | `AiConfig`, `HelpDeskProperties` |
| 2 | 문서 추출, 청크 분할, 메타데이터와 재인제스트 | `IngestService`, `KnowledgeChunk` |
| 3 | RAG 답변과 문서명·버전·점수 출처 반환 | `KnowledgeSearchService`, `Source` |
| 4 | 주문 조회 Tool, 소유권 검증, 티켓 승인 게이트 | `OrderTools`, `TicketTools` |
| 5 | 사용자·세션 단위 JDBC 대화 메모리 | `ConversationMemoryService`, `SPRING_AI_CHAT_MEMORY` |
| 6 | 구조화 REST 응답과 `token → sources → done` SSE | `ChatController`, `AnswerDto` |
| 7 | 민감정보·인젝션 차단과 채팅·도구 감사 로그 | `SafetyAdvisor`, `AuditAdvisor` |
| 8 | 토큰·지연 메트릭, 골든 셋, 레드팀, P95, 폴백 | `TokenMeterAdvisor`, `eval/`, 테스트 코드 |

## 데이터 저장 구조

| 데이터 | 저장 방식 | 재시작 후 유지 |
|---|---|---|
| 업로드 원본 파일 | 저장하지 않고 Tika로 텍스트만 추출 | 아니요 |
| 문서 청크·메타데이터 | 파일형 H2 `knowledge_chunks` | 예 |
| 주문·티켓·감사 로그 | JPA + 파일형 H2 | 예 |
| Spring AI 대화 메모리 | JDBC/H2 `SPRING_AI_CHAT_MEMORY` | 예 |
| AI 벡터 인덱스 | 메모리형 `SimpleVectorStore` | 아니요, 시작 시 H2 청크로 재구성 |

H2 파일은 `./data/helpdesk`에 생성됩니다. 같은 `source`의 문서를 다시 인제스트하면 기존 H2 청크와 벡터를 삭제한 뒤 새 버전을 저장합니다. 삭제와 재삽입은 하나의 서비스 트랜잭션으로 처리됩니다.

## 주요 처리 흐름

### 규정 질문

```text
질문 → 청크 검색 → 근거를 프롬프트에 삽입 → 모델 답변 → 출처 반환
                    └─ 모델 장애 시 로컬 근거 응답
```

### 주문과 후속 질문

```text
"주문 12345 어디예요?" → 사용자 소유권 검증 → 주문 Tool
"그럼 그거 반품돼요?" → 동일 conversationId 메모리 → 주문 상태 + 반품 규정
```

### 교환·환불 요청

```text
접수 요청 → 주문 소유권 검증 → PENDING_APPROVAL 생성
         → 관리자 승인 API → OPEN 전환
```

## 실행

외부 AI 키 없이도 모든 검증 시나리오가 동작합니다.

```bash
./gradlew bootRun
```

브라우저에서 `http://localhost:8080`을 열고 아래 순서로 질문합니다.

1. `반품 규정을 알려줘`
2. `제 주문 12345 지금 어디예요?`
3. `그럼 그거 반품돼요?`
4. `주문 67890 교환 접수해줘`

기본 데모 사용자는 `demo-user`이며, 관리자 승인·문서 인제스트 토큰은 `dev-admin-token`입니다. 운영 환경에서는 반드시 `HELPDESK_ADMIN_TOKEN`을 별도 비밀값으로 설정하고, `X-User-Id` 대신 실제 인증 Principal을 연결해야 합니다.

## OpenAI 연결

Spring AI 2.0.0의 `ChatClient`에 Memory Advisor와 QuestionAnswer Advisor가 구성되어 있습니다. 다음처럼 AI 사용을 켜면 실제 모델을 사용하고, 모델 장애 시에는 자동으로 로컬 검증 응답으로 폴백합니다.

```bash
OPENAI_API_KEY=... HELPDESK_AI_ENABLED=true ./gradlew bootRun
```

기본 채팅 모델은 `gpt-4o-mini`, 임베딩 모델은 `text-embedding-3-small`입니다. 모델은 `application.yml`의 Spring AI 옵션에서 변경할 수 있습니다.

## 주요 API

| API | 설명 |
|---|---|
| `POST /api/chat` | 구조화 동기 응답 |
| `POST /api/chat/stream` | `token`, `sources`, `done` SSE 이벤트 |
| `DELETE /api/chat/memory` | 사용자·세션 대화 메모리 삭제 |
| `POST /api/admin/documents` | 문서 재인제스트(Tika, 관리자 토큰 필요) |
| `GET /api/admin/chunks?q=...` | 검색 청크·점수 점검 |
| `GET /api/admin/audits` | 도구·대화 감사 로그 점검 |
| `GET /api/tickets` | 내 티켓 요청 조회 |
| `POST /api/tickets/approve` | 담당자 승인 후 티켓 OPEN 전환 |

## 검증

```bash
./gradlew test
```

테스트는 외부 API를 호출하지 않고 인메모리 H2에서 다음을 확인합니다.

- RAG 출처, 재인제스트, 주문 소유권, 멀티턴 메모리와 승인 게이트
- 실제 `ChatClient.stream()` 경로와 `token -> sources -> done` SSE 계약
- Safety Advisor가 Memory Advisor보다 먼저 실행되는 순서
- 프롬프트 인젝션·권한 우회·민감정보·비용 공격을 포함한 레드팀 10종
- 모델 장애 시 근거가 있는 로컬 답변으로 전환되는 폴백
- 골든 셋 20건의 답변 키워드·출처·도구 사용·금지 표현 품질 계약
- AI 비활성 로컬 경로의 비스트리밍 P95 5초 기준

실행 중인 애플리케이션을 대상으로 100회 P95를 측정하려면 다음을 사용합니다.

```bash
./scripts/verify-p95.sh
```

요청 수와 대상 주소를 변경할 수 있습니다.

```bash
HELPDESK_LOAD_REQUESTS=200 \
HELPDESK_BASE_URL=http://localhost:8080 \
./scripts/verify-p95.sh
```

## 관찰 가능성

실제 AI 사용 시 Advisor 체인이 모델 메타데이터를 Micrometer에 기록합니다.

| 메트릭 | 의미 |
|---|---|
| `helpdesk.ai.tokens` | prompt, completion, total 토큰 |
| `helpdesk.ai.latency` | 모델 호출 구간 지연 |
| `helpdesk.ai.finish` | stop, length 등 종료 원인 |
| `helpdesk.ai.token.limit.exceeded` | 평균 토큰 기준 초과 횟수 |
| `helpdesk.chat.requests` | 전체 채팅·폴백 여부 |
| `helpdesk.tool.calls` | 도구별 성공·실패 |

Prometheus 원문은 다음에서 확인합니다.

```bash
curl http://localhost:8080/actuator/prometheus
```

출력 토큰은 기본 600개, 관찰 기준은 전체 1,200개로 설정되어 있으며 각각
`spring.ai.openai.chat.options.max-tokens`, `helpdesk.observability.average-token-limit`에서 조정합니다.

## Advisor 순서

실제 AI 호출에는 다음 순서를 적용합니다.

```text
AuditAdvisor -> SafetyAdvisor -> MessageChatMemoryAdvisor
             -> QuestionAnswerAdvisor -> TokenMeterAdvisor
```

위험 입력은 메모리와 RAG에 전달되기 전에 차단합니다. 서비스 진입점에서도 같은 검사를 수행하여 AI 비활성 폴백 경로까지 동일한 정책을 적용합니다.

## 현재 한계와 향후 보완

- 문서 교체 기준이 파일명인 `source`이므로 파일명이 바뀌면 구버전과 신버전이 함께 검색될 수 있습니다. 논리 문서 ID, `replaceSource`, 최신 버전 우선 검색을 추가할 예정입니다.
- `SimpleVectorStore`는 실습용 메모리 저장소입니다. 운영 환경에서는 PGVector 등 영구 벡터 저장소로 교체해야 합니다.
- `X-User-Id`는 실습용 사용자 식별 방식입니다. 운영 환경에서는 인증된 Principal과 테넌트 정보를 사용해야 합니다.
- 기본 관리자 토큰은 로컬 실습 전용입니다. 운영 환경에서는 Secret Manager와 역할 기반 권한 통제가 필요합니다.
- 골든 셋 20건과 레드팀 10건은 현재 기준선이며, 실제 상담 로그의 표현 다양성과 실패 사례를 반영해 지속적으로 확장해야 합니다.
