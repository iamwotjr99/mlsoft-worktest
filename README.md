# 엠엘소프트 과제 테스트

## ① 빌드·실행 방법 (오프라인 설치 포함)

### 1. 사전 준비 (온라인 환경에서 폐쇄망 반입 산출물 생성)
외부 네트워크가 차단된 폐쇄망 환경에서 즉시 실행할 수 있도록 Docker 이미지와 실행 JAR(또는 Gradle 캐시)를 반입합니다.

```bash
# 1) MySQL 8.0 Docker 이미지 tar 추출
docker pull mysql:8.0
docker save -o mysql-8.0.tar mysql:8.0

# 2) 실행 가능한 Fat JAR 빌드 (외부 CDN·외부 API 의존성 없음)
./gradlew clean bootJar
# 산출물: build/libs/mlsoft-work-0.0.1-SNAPSHOT.jar
```

### 2. 오프라인(폐쇄망) 설치 및 실행
```bash
# 1) 반입한 MySQL 8.0 이미지 로드
docker load -i mysql-8.0.tar

# 2) MySQL 8.0 컨테이너 기동 (init.sql 자동 실행)
docker compose up -d --wait

# 3) 애플리케이션 실행 (반입한 JAR 실행)
java -jar build/libs/mlsoft-work-0.0.1-SNAPSHOT.jar
```

### 3. 로컬 개발 실행 및 테스트 검증
```bash
# 개발 서버 기동
./gradlew bootRun

# 전체 테스트 실행 (외부 DB·Docker 불필요, H2 MODE=MySQL 인메모리 실행)
./gradlew test

# 폐쇄망에서 반입된 Gradle 캐시로 오프라인 테스트 실행
./gradlew --offline test
```
---

## ② API 목록

로그인/로그아웃 API는 제공하지 않으며, 사전 발급 토큰(`Authorization: Bearer <api_token>`)과 단말 HMAC 헤더로 인증·인가를 수행합니다.
> 초기 시딩 데이터([init.sql](init.sql)): `VIEWER`(`viewer-token-001`), `ADMIN`(`admin-token-001`), 단말 10,000건(`DEV-00001` ~ `DEV-10000` / `secret-key-00001` ~ `secret-key-10000`, 10개 부서·미보고 2,000건)

| Method | Endpoint | 인증 / 인가 | 주요 파라미터·요청 본문 | 성공 / 주요 오류 응답 |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/devices/status` | 단말 HMAC (`X-Device-Id`, `X-Timestamp`, `X-Signature`) | Body: `deviceId`(필수), `ip`, `mac`, `os`, `agentVersion`, `antivirusRunning`, `antivirusUpdatedAt`, `reportedAt`(`OffsetDateTime`, 필수) | `200 OK` / `400`, `401`, `404` |
| `GET` | `/api/devices/unreported` | `Bearer <api_token>` (`VIEWER`, `ADMIN`) | Query: `department`(선택), `page`(기본 `0`), `size`(기본 `20`, 최대 `1000`) | `200 OK` / `400`, `401` |
| `POST` | `/api/devices/{deviceId}/block` | `Bearer <api_token>` (`ADMIN` 전용) | Body: `reason`(필수, 공백 불가) | `200 OK` / `400`, `401`, `403`, `404`, `409` |
| `POST` | `/api/devices/{deviceId}/unblock` | `Bearer <api_token>` (`ADMIN` 전용) | Body: `reason`(필수, 공백 불가) | `200 OK` / `400`, `401`, `403`, `404`, `409` |

- **공통 에러 응답 포맷 (`ErrorResponse`):**
  ```json
  {
    "errorCode": "FORBIDDEN",
    "message": "단말 차단/해제는 ADMIN 권한만 수행할 수 있습니다.",
    "timestamp": "2026-11-29T21:40:00.123456"
  }
  ```

### `curl` 호출 예시
```bash
# 1) 단말 상태 보고 (HMAC-SHA256 서명: timestamp + ":" + rawBody)
TS=$(date +%s)
BODY='{"deviceId":"DEV-00001","ip":"10.1.0.99","mac":"00:1A:2B:00:00:01","os":"macOS 15.2","agentVersion":"1.3.0","antivirusRunning":true,"antivirusUpdatedAt":"2026-11-29","reportedAt":"2026-11-29T21:40:00+09:00"}'
SIG=$(printf '%s' "${TS}:${BODY}" | openssl dgst -sha256 -hmac "secret-key-00001" | awk '{print $NF}')

curl -i -X POST http://localhost:8080/api/devices/status \
  -H "Content-Type: application/json" \
  -H "X-Device-Id: DEV-00001" \
  -H "X-Timestamp: ${TS}" \
  -H "X-Signature: ${SIG}" \
  -d "${BODY}"

# 2) 미보고 단말 조회 (VIEWER 허용 — 부서 필터 선택)
curl -i -H "Authorization: Bearer viewer-token-001" \
  "http://localhost:8080/api/devices/unreported?department=DEV&page=0&size=20"

# 3) VIEWER 차단 시도 -> 403 Forbidden
curl -i -X POST http://localhost:8080/api/devices/DEV-00001/block \
  -H "Authorization: Bearer viewer-token-001" \
  -H "Content-Type: application/json" \
  -d '{"reason":"권한 없는 차단 시도"}'

# 4) ADMIN 차단 및 해제 -> 200 OK (상태 변경 + 감사 로그 원자적 커밋)
curl -i -X POST http://localhost:8080/api/devices/DEV-00001/block \
  -H "Authorization: Bearer admin-token-001" \
  -H "Content-Type: application/json" \
  -d '{"reason":"악성코드 탐지"}'

curl -i -X POST http://localhost:8080/api/devices/DEV-00001/unblock \
  -H "Authorization: Bearer admin-token-001" \
  -H "Content-Type: application/json" \
  -d '{"reason":"조치 완료"}'
```

---

## ③ 설계 결정 3가지와 이유

### 결정 1. 물리적 FK·JPA 연관관계 미사용 및 식별자 참조 채택
- **결정:** `device_state_logs`, `device_audit_logs` 테이블에 물리적 외래키(FK)를 생성하지 않고, JPA 엔티티도 `@ManyToOne` 대신 `deviceId`, `actorId` 식별자 값만 보관합니다. 인터셉터 또한 Repository에 직접 접근하지 않고 `MemberService` / `DeviceService`만 호출하도록 계층 경계를 고정했습니다.
- **이유:** 수만 대 단말이 주기적으로 상태를 보고하는 쓰기 집약 구조에서 FK는 매 `INSERT`마다 부모 행(`device_info`)에 공유 락(Shared Lock) 경합을 유발합니다. 식별자 참조는 쓰기 경합과 JPA 지연 로딩(N+1) 위험을 제거하며, 차단/해제 트랜잭션 범위를 필요한 엔티티로 최소화합니다.

### 결정 2. 단말 HMAC-SHA256 인증(±5분 검증) + 본문 캐싱 필터 + 서버 수신 시각 기준 판정
- **결정:**
  1. `POST /api/devices/status` 전용 `CachedBodyRequestFilter`(`OncePerRequestFilter`)와 `CachedBodyHttpServletRequest`를 두어 요청 본문 바이트를 캐싱합니다.
  2. `DeviceHmacInterceptor`가 `HMAC-SHA256(secretKey, timestamp + ":" + rawBody)`를 상수시간(`MessageDigest.isEqual`) 비교하고, `X-Timestamp`의 ±5분 오차를 검증합니다.
  3. 요청 본문의 `reportedAt`은 `OffsetDateTime`으로 받아 `Asia/Seoul` 기준 `LocalDateTime`으로 변환해 `device_state_logs.reported_at`에 보존하고, 미보고 판정에 쓰는 `device_info.last_reported_at`은 서버 수신 시각(`received_at`)으로 갱신합니다.
- **이유:**
  - 서블릿 `InputStream`은 1회 소비 시 재읽기가 불가해 인터셉터 HMAC 검증과 컨트롤러 `@RequestBody` 파싱이 충돌하므로 본문 캐싱 래퍼로 해결했습니다.
  - `timestamp` 서명 포함 및 ±5분 제한은 탈취된 요청의 재전송 공격(Replay Attack)을 방어하면서 사내 PC 시계 오차·네트워크 지연을 허용하는 균형점입니다.
  - 단말 시계는 오차나 조작 가능성이 있어 미보고 판정은 서버 수신 시각을 신뢰원(Source of Truth)으로 삼고, 단말 보고 시각은 감사/추적용으로 별도 보존했습니다.

### 결정 3. Java 서버 기준 시각(`threshold`) 전달 + 폐쇄망 대응 H2(`MODE=MySQL`) 테스트 전략
- **결정:**
  1. 미보고 단말 조회 시 기준 시각(`threshold = LocalDateTime.now(clock).minusMinutes(5)`)을 SQL 함수 대신 Java 서버에서 `Clock` 빈으로 계산해 바인드 파라미터(`< :threshold`)로 전달하고, `last_reported_at ASC`(장기 미보고 단말 우선 점검)로 정렬합니다.
  2. 테스트 환경은 Testcontainers 대신 인메모리 H2(`MODE=MySQL;DATABASE_TO_LOWER=TRUE`)를 사용합니다.
- **이유:**
  - 고정 `Clock` 주입으로 `4분 59초`·`5분 00초`·`5분 01초` 경계값을 100% 결정적으로 검증할 수 있고, MySQL 옵티마이저가 인덱스를 일관되게 선택합니다.
  - 폐쇄망 환경에서는 외부 레지스트리 이미지 Pull이 불가하므로, Docker/네트워크 의존 없는 H2(`MODE=MySQL`)로 단위·슬라이스·통합 테스트 38건을 항상 재현 가능하게 구성했습니다.

---

## ④ 알려진 한계와 못 한 부분의 계획

| 항목 | 현재 알려진 한계 | 향후 개선 계획 |
| :--- | :--- | :--- |
| **±5분 구간 내 재전송(Replay)** | 타임스탬프 ±5분 오차 검증만 수행하며, 5분 이내 동일 요청의 중복 재전송을 막는 Nonce 저장소는 미구현 | `X-Nonce` 헤더 추가 및 Redis(또는 메모리/DB) 5분 TTL 중복 체크로 윈도우 내 재전송 완전 차단 |
| **상태 보고 이력 테이블 비대화** | `device_state_logs`가 단말 수 × 보고 주기만큼 무한 누적되어 장기 운영 시 디스크·조회 부담 증가 | `received_at` 기준 일/월 단위 MySQL Range 파티셔닝 및 보존 기간(예: 90일) 경과 파티션 아카이빙/드롭 배치 도입 |
| **키/토큰 평문 저장 및 로테이션** | 과제 스키마 기준 `api_token`·`secret_key`를 DB에 평문 저장하며 키 교체 API 미구현 | `api_token`은 SHA-256 해시 저장, `secret_key`는 KMS/AES-GCM 암호화 저장 및 무중단 키 로테이션(Dual-Key 유예 기간) 적용 |
| **깊은 페이지(Deep Offset) 비용** | `OFFSET` 기반 페이징은 미보고 건수가 매우 많아 뒤쪽 페이지를 조회할수록 스캔 비용이 증가 | `(last_reported_at, device_id)` 복합 커서 기반 Keyset Pagination API 병행 제공 |
| **다중 동시 부하 테스트 미실행** | 단일 세션 SQL `EXPLAIN ANALYZE`와 자동화 테스트만 수행했고, 다중 쓰기·조회 동시 부하(k6/JMeter)는 미측정 | 컨테이너 CPU/메모리 제한 환경에서 k6로 상태 보고(쓰기) + 미보고 조회(읽기) 혼합 부하 테스트 수행 및 커넥션 풀(HikariCP) 튜닝 |

---

## ⑤ 성능 근거와 측정 조건

### 1. 실행 환경 및 측정 조건
- **호스트 환경:** macOS 15.6.1 (Build 24G90), Apple M1 Pro (10-core), RAM 16 GB
- **DB 환경:** Docker `mysql:8.0` (MySQL 8.0.46), `innodb_buffer_pool_size = 128 MB`, `time_zone = +09:00`
- **데이터 건수 및 분포 ([init.sql](init.sql)):**
  - `device_info` 총 **10,000건** (10개 부서 × 1,000건)
  - 5분 초과 미보고 단말 **2,000건** (부서당 200건, 6분~12시간 전 분산, 전체 선택도 20%)
  - 정상 보고 단말 **8,000건** (부서당 800건, 0초~3분 59초 전 분산)
  - 적재 직후 `ANALYZE TABLE device_info, member;`로 옵티마이저 통계 반영 완료 상태
- **동시 요청 수:** **1** (단일 MySQL 세션에서 `EXPLAIN ANALYZE` 직접 실행)
- **적용 인덱스:**
  - `idx_device_dept_reported (department, last_reported_at)`
  - `idx_device_last_reported (last_reported_at)`

### 2. 미보고 단말 조회 실행 계획 (`EXPLAIN ANALYZE` 실측)

#### (1) 부서 필터 미보고 조회 (`department = 'DEV'`, 페이지 크기 20)
```sql
EXPLAIN ANALYZE
SELECT device_id, department, ip, mac, os, agent_version, antivirus_running, antivirus_updated_at, is_blocked, last_reported_at
FROM device_info
WHERE department = 'DEV'
  AND last_reported_at < @threshold
ORDER BY last_reported_at ASC
LIMIT 20 OFFSET 0;
```
```text
-> Limit: 20 row(s)  (cost=167 rows=20) (actual time=0.171..0.175 rows=20 loops=1)
    -> Index range scan on device_info using idx_device_dept_reported over (department = 'DEV' AND last_reported_at < '2026-11-29 21:38:37.894735'), with index condition: ((device_info.department = 'DEV') and (device_info.last_reported_at < <cache>((@threshold))))  (cost=167 rows=200) (actual time=0.165..0.168 rows=20 loops=1)
```
- **페이징 `COUNT` 쿼리:**
```text
-> Aggregate: count(device_info.device_id)  (cost=63.4 rows=1) (actual time=0.106..0.106 rows=1 loops=1)
    -> Filter: ((device_info.department = 'DEV') and (device_info.last_reported_at < <cache>((@threshold))))  (cost=43.4 rows=200) (actual time=0.00971..0.0977 rows=200 loops=1)
        -> Covering index range scan on device_info using idx_device_dept_reported over (department = 'DEV' AND last_reported_at < '2026-11-29 21:38:37.894735')  (cost=43.4 rows=200) (actual time=0.00858..0.0501 rows=200 loops=1)
```

#### (2) 전체 미보고 조회 (부서 필터 없음, 페이지 크기 20)
```sql
EXPLAIN ANALYZE
SELECT device_id, department, ip, mac, os, agent_version, antivirus_running, antivirus_updated_at, is_blocked, last_reported_at
FROM device_info
WHERE last_reported_at < @threshold
ORDER BY last_reported_at ASC
LIMIT 20 OFFSET 0;
```
```text
-> Limit: 20 row(s)  (cost=1066 rows=20) (actual time=0.177..0.181 rows=20 loops=1)
    -> Index range scan on device_info using idx_device_last_reported over (last_reported_at < '2026-11-29 21:38:37.894735'), with index condition: (device_info.last_reported_at < <cache>((@threshold)))  (cost=1066 rows=2000) (actual time=0.177..0.179 rows=20 loops=1)
```
- **페이징 `COUNT` 쿼리:**
```text
-> Aggregate: count(device_info.device_id)  (cost=616 rows=1) (actual time=0.752..0.752 rows=1 loops=1)
    -> Filter: (device_info.last_reported_at < <cache>((@threshold)))  (cost=416 rows=2000) (actual time=0.00933..0.667 rows=2000 loops=1)
        -> Covering index range scan on device_info using idx_device_last_reported over (last_reported_at < '2026-11-29 21:38:37.894735')  (cost=416 rows=2000) (actual time=0.00863..0.29 rows=2000 loops=1)
```

### 3. 결과 해석 및 측정 조건의 한계
- **성능 근거:**
  - 부서 필터 조회(`0.175 ms`)와 전체 조회(`0.181 ms`) 모두 `filesort` 없이 인덱스 정렬 순서를 그대로 활용해 `Index range scan` 후 `LIMIT 20`에서 조기 종료되었습니다.
  - Spring Data JPA `Page` 반환 시 함께 실행되는 `COUNT` 쿼리 역시 테이블 본문 접근 없이 `Covering index range scan`(`0.106 ms` / `0.752 ms`)으로 처리됩니다.
- **측정 조건의 한계:**
  1. **단일 세션(동시 요청 1) 측정:** 수백~수천 건/초의 동시 상태 보고(`UPDATE device_info` + `INSERT device_state_logs`)가 동시에 발생하는 쓰기 경합 상황의 락 대기 및 Buffer Pool 경합은 포함되지 않았습니다.
  2. **데이터 규모 및 선택도 한계:** 10,000건 기준(미보고 20%)에서 전체 데이터가 128 MB Buffer Pool에 적재 가능한 워밍 상태입니다. 장애 등으로 미보고 비율이 50%를 크게 초과할 경우 MySQL 옵티마이저가 `idx_device_last_reported` 대신 Full Table Scan을 선택할 수 있습니다.
  3. **네트워크·직렬화 시간 미포함:** 위 수치는 MySQL 내부 SQL 실행 시간 기준입니다. Spring MVC 관련 수행 시간은 제외되어 있습니다.
