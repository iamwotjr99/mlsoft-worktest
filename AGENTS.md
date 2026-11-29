# 사내 단말 관리 서버 백엔드 공통 지침

## 0. 작업 진행 원칙
1. **계획 우선 (Plan First):** 기능 구현·리팩토링 요청 시 코드를 바로 수정하지 않고, 대상 파일·레이어 설계·테스트 전략을 짧게 정리해 먼저 확인받는다. (단순 오타·1줄 설정 수정 등 명백한 소규모 작업은 예외)
2. **구현 (Implement):** 승인된 계획과 본 문서의 규칙에 따라 구현한다. `TEST_SCENARIOS.md`를 읽고 모든 테스트 케이스를 누락없이 구현한다.
3. **검증 (Verify):** 핵심 시나리오 테스트를 작성하고 `./gradlew test` 전체 통과를 확인한 뒤 완료 보고한다.

---

## 1. 기술 스택 및 환경
- **Language / Runtime:** Java 17 (LTS)
- **Framework:** Spring Boot 3.x (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`)
- **Build Tool:** Gradle (`./gradlew`)
- **Database:** MySQL 8.0 (Docker)
- **Test:** JUnit 5, Spring Boot Test (`MockMvc`), H2 (`MODE=MySQL`)

---

## 2. 아키텍처 및 패키지 구조 (도메인 레이어 구조)
각 도메인 패키지 내부를 계층(`controller`, `service`, `domain`, `repository`, `dto`)으로 분리하며, 공통 인프라·인증·예외·응답 코드는 `global`에 위치한다.

```text
com.example.devicemanager
├── global          # config, auth(Interceptor, HmacVerifier), error(GlobalExceptionHandler, ErrorCode, BusinessException)
├── device          # 단말 상태 수신, 미보고 단말 조회, 차단/해제 및 감사 로그
└── member          # 관리자 계정 및 권한(VIEWER, ADMIN)
```

### 레이어별 책임 및 경계 규칙
1. **Controller (`controller`)**:
   - HTTP 요청 파싱·입력값 검증(`@Valid`)·응답 변환만 담당한다.
   - 비즈니스 로직 금지, **JPA Entity 직접 수신/반환 금지**.
2. **Service (`service`)**:
   - 유스케이스 흐름 제어 및 트랜잭션 경계 관리.
   - 조회 전용 메서드는 **`@Transactional(readOnly = true)`** 적용.
3. **Domain (`domain`)**:
   -  순수 POJO와 JPA `@Entity`를 분리하지 않고 **`@Entity`에 비즈니스 메서드를 직접 응집**시킨다.
   - 무분별한 `@Setter` 사용을 금지한다. (`recordStatus()`, `block()`, `unblock()` 등 행위 메서드로 상태 전이 캡슐화)
   - N+1 및 트랜잭션 범위 축소를 위해 테이블 간 연관관계 매핑 대신 **식별자(ID) 참조**를 원칙으로 한다.
4. **Repository (`repository`)**:
   - Spring Data JPA 기반 데이터 접근만 담당하며, 인덱스 친화적인 쿼리를 작성한다.
5. **DTO (`dto`)**:
   - Java 17 `record` 사용을 기본으로 한다.

## 3. DB 스키마 (MySQL 8.0)
- DB 예약어 충돌 방지를 위해 `user` 대신 `member`를 사용한다.
- 시간 타입은 `DATETIME(6)`을 사용하며, 애플리케이션과 JDBC 타임존(`Asia/Seoul`)을 통일한다.

1. **`device_info`** (단말 기본 정보 + 최신 상태)
   - 컬럼: `device_id` (PK, VARCHAR), `secret_key` (VARCHAR, NOT NULL), `department` (VARCHAR, NOT NULL), `ip` (VARCHAR), `mac` (VARCHAR), `os` (VARCHAR), `agent_version` (VARCHAR), `antivirus_running` (BOOLEAN), `antivirus_updated_at` (DATE), `is_blocked` (BOOLEAN, NOT NULL), `last_reported_at` (DATETIME(6), NOT NULL), `updated_at` (DATETIME(6))
   - **필수 인덱스:**
     - `idx_device_dept_reported (department, last_reported_at)` — 부서 필터 + 미보고 조회
     - `idx_device_last_reported (last_reported_at)` — 전체 미보고 조회
2. **`member`** (관리자, 조회용 계정)
   - 컬럼: `id` (BIGINT AUTO_INCREMENT PK), `username` (VARCHAR, UNIQUE), `role` (`VIEWER` | `ADMIN`), `api_token` (VARCHAR, UNIQUE)
3. **`device_state_logs`** (에이전트 상태 보고 이력)
   - 컬럼: `id` (BIGINT AUTO_INCREMENT PK), `device_id` (VARCHAR, NOT NULL), `ip` (VARCHAR), `mac` (VARCHAR), `os` (VARCHAR), `agent_version` (VARCHAR), `antivirus_running` (BOOLEAN), `antivirus_updated_at` (DATE), `reported_at` (DATETIME(6), NOT NULL), `received_at` (DATETIME(6), NOT NULL)
4. **`device_audit_logs`** (차단/해제 감사 로그)
   - 컬럼: `id` (BIGINT AUTO_INCREMENT PK), `device_id` (VARCHAR, NOT NULL), `actor_id` (BIGINT, NOT NULL), `action` (`BLOCK` | `UNBLOCK`), `reason` (VARCHAR, NOT NULL), `created_at` (DATETIME(6), NOT NULL)

## 4. 인증·인가 및 핵심 API 규칙
- **로그인/로그아웃 API는 구현하지 않는다.**
- **관리자 인증 (`HandlerInterceptor`):**
  - 헤더 `Authorization: Bearer <api_token>`으로 `member` 조회. (미인증 `401`)
  - `VIEWER`: 미보고 단말 조회만 허용. 차단/해제 API 호출 시 **`403 Forbidden`** 반환.
  - `ADMIN`: 조회 및 차단/해제 모두 허용.
- **단말 인증 (`POST /api/devices/status`):**
  - 헤더 `X-Device-Id`, `X-Timestamp`, `X-Signature` 검증.
  - `HMAC-SHA256(secret_key, timestamp + ":" + rawRequestBody)` 검증 및 타임스탬프 허용 오차(±5분) 체크. (실패 시 `401`)
- **시각 처리 및 미보고 조회 최적화:**
  - 단말의 시간 데이터 오차·조작 방어를 위해 `device_info.last_reported_at`은 **서버 수신 시각(`received_at`)** 기준으로 갱신하고, 단말이 보낸 `reportedAt`은 `device_state_logs`에 별도 보관한다.
  - 미보고 조회(`GET /api/devices/unreported?department={optional}&page={0}&size={20}`) 시 기준 시각(`threshold = LocalDateTime.now().minusMinutes(5)`)은 **Java 서버에서 계산해 파라미터로 전달**한다.
  - 조회 쿼리 작성 시, 인덱스를 사용한다.
- **오프라인(폐쇄망) 실행 제약:**
  - 외부 API 호출, 외부 CDN 리소스(Swagger 외부 스크립트 등) 의존성을 일절 추가하지 않는다.
  - `docker-compose.yml`은 오프라인 이미지 반입(`docker save` / `docker load`)으로 즉시 기동 가능하게 구성한다.