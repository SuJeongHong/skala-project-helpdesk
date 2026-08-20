# SKALA HelpDesk AI

사내 규정(RAG), 주문·티켓 도구, 대화 메모리, 민감정보 차단, 승인 게이트, 감사 로그와 SSE를 하나의 Spring Boot 애플리케이션으로 묶은 종합 실습 프로젝트입니다.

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

기본 모델은 `gpt-4o-mini`이며 `OPENAI_CHAT_MODEL`로 바꿀 수 있습니다.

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

문서, 주문, 티켓, 대화 메모리와 감사 이벤트는 로컬 H2 파일(`./data/helpdesk`)에 유지됩니다. 같은 `source`의 문서를 재인제스트하면 기존 청크를 먼저 삭제합니다.

## 검증

```bash
./gradlew test
```

테스트는 외부 API를 호출하지 않고 인메모리 H2에서 RAG 출처, 주문 소유권, 멀티턴 메모리, 승인 게이트, 민감정보 차단과 SSE 계약을 확인합니다.
