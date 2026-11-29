# TEST_SCENARIOS.md — 사내 단말 관리 서버 테스트 명세

이 문서는 AI Agent가 테스트 코드를 작성·검증할 때 반드시 포함해야 하는 레이어별 단위 테스트 및 통합 테스트 시나리오를 정의한다.

## 0. 테스트 작성 원칙
- **레이어별 책임 분리:** 하위 레이어에서 이미 검증한 세부 로직을 상위 레이어에서 중복 검증하지 않고, 각 계층의 고유 책임에 집중한다.
- **시각 제어:** 5분 경계값 테스트의 결정적(Deterministic) 실행을 위해 기준 시각을 명확히 고정해 검증한다.
- **금지 사항:** 테스트 실패 시 단언문을 완화하거나 `@Disabled`로 절때 우회하지 않는다.

---

## 1. 도메인 레이어 — 순수 단위 테스트 (JUnit 5)
`DeviceInfo`, `Member` 등 엔티티의 상태 전이 및 도메인 규칙만 검증한다.

- **단말 상태 보고 반영 (`DeviceInfo.recordStatus`)**
  - 정상 상태 보고 시 `lastReportedAt`이 전달받은 서버 수신 시각(`receivedAt`)으로 갱신된다.
  - `ip`, `mac`, `os`, `agentVersion`, `antivirusRunning`, `antivirusUpdatedAt` 최신 상태가 함께 갱신된다.
- **단말 차단 / 해제 (`DeviceInfo.block`, `DeviceInfo.unblock`)**
  - 정상 단말을 차단하면 `isBlocked`가 `true`로 변경된다.
  - 차단된 단말을 해제하면 `isBlocked`가 `false`로 변경된다.
  - 이미 차단된 단말을 다시 차단하거나, 이미 해제된 단말을 다시 해제할 때의 예외를 던진다.
- **관리자 권한 판별 (`Member`)**
  - `ADMIN` 권한은 차단/해제 권한 검사(`canManageDevice()` 등)를 통과한다.
  - 'VIEWER' 권한을 가진 Member가 차단/해제 권한 검사 시도 시, `403` 예외를 던진다.

---

## 2. 서비스 레이어 — 단위 테스트 (JUnit 5 + Mockito)
Repository를 Mock 처리하여 유스케이스 오케스트레이션, 예외 흐름, 감사 로그 생성 호출 여부를 검증한다.

- **상태 보고 수신 (`reportStatus`)**
  - 존재하는 `deviceId`로 요청 시 `device_info` 최신 시각 기준 갱신과 `device_state_logs` `save()`가 모두 호출된다.
  - 존재하지 않는 `deviceId`로 요청 시 `404` 예외가 발생하며 로그 저장이 호출되지 않는다.
- **미보고 단말 조회 (`getUnreportedDevices`)**
  - `department` 파라미터가 없으면 전체 미보고 조회 메서드를 호출한다.
  - `department` 파라미터가 있으면 부서 필터 미보고 조회 메서드를 호출한다.
- **단말 차단 / 해제 (`blockDevice`, `unblockDevice`)**
  - 차단 시 단말 상태가 `isBlocked = true`로 변경되고, `device_audit_logs`에 `actorId`, `action=BLOCK`, `reason`으로 저장이 호출된다.
  - 해제 시 단말 상태가 `isBlocked = false`로 변경되고, `device_audit_logs`에 `actorId`, `action=UNBLOCK`, `reason`으로 저장이 호출된다.
  - 존재하지 않는 `deviceId` 차단/해제 시 `404` 대응 예외가 발생하고 감사 로그가 저장되지 않는다.

---

## 3. 레포지토리 레이어 — 슬라이스 테스트 (`@DataJpaTest`)
실제 쿼리 동작, 5분 경계값 필터링, 부서 조건 및 페이징 결과를 검증한다.

- **미보고 단말 조회 쿼리 (`last_reported_at < :threshold`)**
  - **경계값 테스트:** 기준 시각(`threshold`) 대비 `4분 59초 전` 단말은 제외, `딱 5분 00초 전` 단말은 제외, `5분 01초 전` 단말은 조회된다.
  - **부서 필터링:** 특정 `department` 지정 시 해당 부서의 미보고 단말만 반환된다.
  - **페이징 및 정렬:** `page`, `size` 요청에 맞게 정확한 건수와 `totalElements`가 반환되며, `last_reported_at` 기준 정렬이 유지된다.

---

## 4. 컨트롤러 레이어 — 웹 슬라이스 테스트 (`@WebMvcTest` + `MockMvc`)
HTTP 요청 파싱, `@Valid` 입력값 검증, 인증/인가 인터셉터, 전역 예외 응답(`GlobalExceptionHandler`)을 검증한다.

- **인증 / 인가 (`HandlerInterceptor`)**
  - `Authorization` 헤더 누락 또는 미등록 토큰 요청 시 `401 Unauthorized` 반환.
  - `VIEWER` 토큰으로 `GET /api/devices/unreported` 호출 시 `200 OK` 반환.
  - `VIEWER` 토큰으로 `POST /api/devices/{id}/block` 또는 `unblock` 호출 시 **`403 Forbidden`** 반환.
  - `ADMIN` 토큰으로 `POST /api/devices/{id}/block` 또는 `unblock` 호출 시 `200 OK` 반환.
- **단말 인증 (`POST /api/devices/status`)**
  - 유효한 단말 인증 헤더(HMAC 서명 또는 단말 키) 요청 시 `200 OK` 반환.
  - 위조된 서명(또는 불일치 키) / 만료된 타임스탬프(±5분 초과) 요청 시 `401 Unauthorized` 반환.
- **입력값 검증 (`@Valid`) 및 예외 포맷**
  - 상태 보고 시 필수 필드(`deviceId`, `reportedAt` 등) 누락되면 `400 Bad Request`와 일관된 에러 JSON(`errorCode`, `message`, `timestamp`) 반환.
  - 차단/해제 시 `reason`이 비어있거나 공백이면 `400 Bad Request` 반환.

---

## 5. 통합 테스트 — 핵심 E2E 및 트랜잭션 원자성 (`@SpringBootTest` + `MockMvc`)
실제 스프링 컨텍스트와 DB 트랜잭션이 묶인 상태에서 핵심 요구사항 4가지를 끝까지 검증한다.

1. **단말 상태 보고 E2E**
   - 유효한 단말 요청 후 DB를 직접 재조회했을 때 `device_info.last_reported_at`이 갱신되었고, `device_state_logs`에 1건이 적재되었는지 확인한다.
2. **미보고 단말 조회 E2E**
   - 정상 단말과 5분 초과 미보고 단말이 섞인 상태에서 `VIEWER` 토큰으로 조회 시 미보고 단말만 정확히 필터링되어 반환되는지 확인한다.
3. **RBAC 차단 방어 E2E**
   - `VIEWER` 토큰으로 차단 요청 시 `403 Forbidden`이 반환되고, DB의 `device_info.is_blocked`는 변경되지 않았으며 `device_audit_logs`에도 행이 쌓이지 않았는지 확인한다.
4. **차단/해제 및 감사 로그 원자성 E2E**
   - `ADMIN` 토큰으로 차단/해제 요청 시 DB에 `device_info.is_blocked` 변경과 `device_audit_logs`(actor, action, reason)가 함께 커밋되는지 확인한다.
   - 감사 로그 저장 단계에서 예외가 발생하면 `device_info.is_blocked` 변경도 함께 롤백되는지 검증한다.

---

## 6. 완료 검증 명령
```bash
./gradlew test
```