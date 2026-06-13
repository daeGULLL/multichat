# Multichat

Java 기반 멀티룸 채팅 애플리케이션입니다. 서버는 Spring Boot + raw WebSocket으로 동작하고, 클라이언트는 Swing 데스크톱 앱으로 동작합니다. 공통 메시지 모델과 룸 정보는 `common` 모듈에서 공유합니다.

실제 배포시에는 ./gradlew :client:fatJar을 거쳐서 common과 client 패키지를 합친 실행 파일을 배포합니다.

## Overview

- 실시간 채팅: WebSocket으로 메시지 송수신
- 멀티룸 지원: 여러 채팅방을 동시에 열 수 있음
- 토큰 기반 입장: 방 생성 시 토큰을 두면 이후 참가자는 같은 토큰이 필요
- 멤버 관리: 현재 방 인원을 조회하고, 투표로 강퇴 가능
- 방 히스토리: 방문한 방을 목록에 유지
- 이모지 메시지: 서버가 허용한 PNG 이모지만 전송 가능
- 관리자 화면: 현재 방 목록과 인원 수 확인

## Module Structure

### `common`
공유 DTO와 공용 상수를 담는 모듈입니다.

- `ChatMessage`: WebSocket 메시지 포맷
- `RoomInfo`: 방 목록/인원 수 정보
- `RoomMemberInfo`: 방 멤버 정보
- `EmojiCatalog`: 허용 이모지 목록

### `server`
채팅 서버와 관리 HTTP API를 담당합니다.

- WebSocket 엔드포인트 제공
- 방/세션/멤버 상태를 인메모리로 관리
- 조인/퇴장/메시지/이모지/투표 강퇴 처리
- `/admin/rooms`, `/admin/rooms/{room}/members` API 제공
- 정적 리소스로 이모지 PNG 서빙

### `client`
Swing 기반 데스크톱 클라이언트입니다.

- 채팅방 탭 UI
- 서버 URL, 닉네임, 토큰 입력
- 멤버 목록 기반 강퇴 투표
- 방문 방 목록 표시 및 재접속
- 관리자 화면 실행

## Architecture

이 프로젝트는 다음 구조를 따릅니다.

- **Client-Server architecture**: 서버와 클라이언트가 분리되어 배포 가능
- **Layered architecture**: `common` / `server` / `client`로 책임 분리
- **DTO pattern**: 네트워크 경계에서는 단순한 데이터 객체만 주고받음
- **Registry pattern**: `RoomRegistry`가 룸 상태와 세션 상태를 중앙에서 관리
- **Command pattern**: 서버 메시지 처리를 타입별 커맨드로 분리
- **Event-driven / broadcast flow**: WebSocket 메시지를 룸 단위로 브로드캐스트

## Responsibility Map

### Presentation Layer
사용자와 직접 상호작용하는 층입니다.

- `client/src/main/java/com/example/multichat/client/ChatClientPanel.java`
  - 채팅 UI 구성
  - 버튼/입력 이벤트 처리
  - 방 목록/멤버 목록 렌더링
- `client/src/main/java/com/example/multichat/client/AdminClientPanel.java`
  - 관리자 화면 UI

### Business / Application Layer
애플리케이션 규칙을 처리하는 층입니다.

- `server/src/main/java/com/example/multichat/server/ChatWebSocketHandler.java`
  - 메시지 타입 확인
  - 커맨드 디스패치
  - 브로드캐스트/에러 응답
- `server/src/main/java/com/example/multichat/server/JoinCommand.java`
- `server/src/main/java/com/example/multichat/server/LeaveCommand.java`
- `server/src/main/java/com/example/multichat/server/MessageCommand.java`
- `server/src/main/java/com/example/multichat/server/EmojiCommand.java`
- `server/src/main/java/com/example/multichat/server/VoteKickCommand.java`

### Shared Layer
클라이언트와 서버가 함께 쓰는 데이터 계약입니다.

- `common/src/main/java/com/example/multichat/common/ChatMessage.java`
- `common/src/main/java/com/example/multichat/common/RoomInfo.java`
- `common/src/main/java/com/example/multichat/common/RoomMemberInfo.java`
- `common/src/main/java/com/example/multichat/common/EmojiCatalog.java`

## Key Data Flows

### 1. Join flow
1. 클라이언트가 room, sender, token, clientId를 포함한 `join` 메시지를 보냄
2. 서버가 `RoomRegistry.canJoin(...)`으로 검증
3. 성공 시 `RoomRegistry.join(...)`으로 상태 등록
4. 서버가 룸 전체에 `system` 메시지 브로드캐스트

### 2. Chat flow
1. 클라이언트가 `message` 메시지를 보냄
2. 서버가 룸 세션 목록을 조회
3. 모든 세션에 동일 메시지를 브로드캐스트

### 3. Vote kick flow
1. 클라이언트가 방 멤버의 `clientId`를 대상으로 투표
2. 서버가 투표 수를 집계
3. 과반수 도달 시 해당 `clientId`를 ban 처리
4. 해당 멤버의 세션을 종료

## RoomRegistry Structure

`RoomRegistry`는 인메모리 룸 상태 저장소입니다.

- `rooms: Map<roomName, Set<WebSocketSession>>`
  - roomName별 실제 연결 세션 저장
- `sessionRooms: Map<sessionId, Set<roomName>>`
  - 세션이 참여한 방 목록 저장
- `roomSenders: Map<roomName, Map<senderName, Set<WebSocketSession>>>`
  - 같은 sender 이름의 세션 추적
- `roomMembers: Map<roomName, Map<clientId, RoomMemberInfo>>`
  - 방 멤버 정보 저장
- `roomClientSessions: Map<roomName, Map<clientId, Set<WebSocketSession>>>`
  - clientId별 세션 추적
- `sessionSenders: Map<sessionId, senderName>`
- `sessionClientIds: Map<sessionId, clientId>`
- `roomTokens: Map<roomName, token>`
- `roomBannedClientIds: Map<roomName, Set<clientId>>`

## Diagrams

### Component diagram

```mermaid
graph LR
  subgraph Client
    UI[ChatClientPanel / AdminClientPanel]
    WSClient[ChatWebSocketClient]
  end

  subgraph Server
    WSHandler[ChatWebSocketHandler]
    Commands[Command classes]
    Registry[RoomRegistry]
    Admin[AdminController]
  end

  UI --> WSClient
  WSClient --> WSHandler
  WSHandler --> Commands
  Commands --> Registry
  Admin --> Registry
  WSHandler -->|broadcast| Sessions[(WebSocketSession(s))]
```

### Vote kick sequence

```mermaid
sequenceDiagram
  participant UI as Client UI
  participant WS as ChatWebSocketClient
  participant H as ChatWebSocketHandler
  participant V as VoteKickCommand
  participant R as RoomRegistry

  UI->>WS: sendVoteKick(targetClientId)
  WS->>H: vote_kick payload
  H->>V: execute(...)
  V->>R: count sessions / register vote
  alt threshold reached
    V->>H: kickTarget(room, targetClientId)
    H->>R: banClientId(room, targetClientId)
    H->>R: getSessionsByClientId(room, targetClientId)
    H->>H: close sessions + broadcast system message
  end
```

## Run Server

If you have Gradle installed locally:

```bash
gradle :server:bootRun
```

Using the wrapper:

```bash
./gradlew :server:bootRun
```

## Run Client

```bash
./gradlew :client:run
```

Admin screen:

```bash
./gradlew :client:run --args="admin"
```

## Package Client

To ship the client as a single runnable JAR with `common` and runtime dependencies bundled:

```bash
./gradlew :client:fatJar
```

Output:

- `client/build/libs/*-all.jar`

If you prefer a folder-based distribution:

```bash
./gradlew :client:installDist
```

Output:

- `client/build/install/client/`

## WebSocket Protocol

### join

```json
{"type":"join","room":"lobby","sender":"alice","token":"","clientId":"uuid-1"}
```

### message

```json
{"type":"message","room":"lobby","sender":"alice","message":"hello","clientId":"uuid-1"}
```

### leave

```json
{"type":"leave","room":"lobby","sender":"alice","clientId":"uuid-1"}
```

### vote_kick

```json
{"type":"vote_kick","room":"lobby","sender":"alice","target":"target-client-id","clientId":"uuid-1"}
```

### emoji

```json
{"type":"emoji","room":"lobby","sender":"alice","emoji":"smile","clientId":"uuid-1"}
```

## Emoji Assets

Place these files under `server/src/main/resources/static/emojis`:

- `smile.png`
- `heart.png`
- `wow.png`
- `sad.png`
- `angry.png`

## Concurrency & Thread Safety

현재 구현은 다중 WebSocket 연결의 동시 접근을 고려하여 설계되었습니다.

### Thread-safe Collections
- `RoomRegistry`의 모든 최상위 맵은 `ConcurrentHashMap` 또는 concurrent set을 사용합니다.
- 세부 맵(nested maps)도 동시 접근 안전성을 위해 `ConcurrentHashMap`으로 구성되어 있습니다.

### Atomic Operations
- `RoomRegistry.join()`, `leave()`, `removeSession()`, `banClientId()` 메서드는 `synchronized`로 보호됩니다. 이렇게 함으로써 복합 작업(여러 맵 업데이트)이 원자적으로 처리됩니다.
- 특히 `join()`에서 토큰 설정 시, 두 클라이언트가 동시에 같은 빈 방에 들어올 때 토큰이 중복 설정되지 않도록 보장합니다.

### Vote Registry
- `VoteKickCommand`의 투표 등록과 임계값 확인 로직은 `handler.voteRegistry`에 대한 synchronized 블록으로 보호됩니다.
- 이를 통해 투표 수 계산과 강퇴 실행 사이의 race condition을 방지합니다.

### 제한 사항
- 현재 동기화는 메서드 및 블록 레벨입니다. 매우 높은 동시성이 필요한 경우, 더 세밀한 잠금(fine-grained locking) 또는 락프리(lock-free) 자료구조를 고려할 수 있습니다.
- `getRoomInfo()`, `getMembers()` 등 읽기 메서드는 비동기화이므로, 동시에 수정되는 맵을 읽을 때 부분적으로 일관성 없는 상태를 볼 수 있습니다. 이는 대부분의 채팅 애플리케이션에서 허용 가능한 수준입니다.

## Notes

- 닉네임만으로는 강퇴 우회를 막을 수 없기 때문에, 현재는 `clientId` 기반으로 멤버를 추적합니다.
- 현재 상태 저장은 인메모리입니다. 서버 재시작 시 방 상태와 강퇴 기록은 초기화됩니다.
- 관리자 API는 인증이 없는 상태이므로, 실제 배포에서는 접근 제어를 추가하는 것이 좋습니다.
- 향후 개선 사항: 데이터베이스 영속화, 분산 락(Redis 등), 더 세밀한 동시성 제어가 고려될 수 있습니다.
