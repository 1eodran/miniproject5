# RE: VIEW · 리뷰로 만드는 나의 책장

KT AIVLE School AI 트랙 · 5차 미니프로젝트 · 14조

RE: VIEW에서는 한 권의 책에 여러 독자의 표지가 생깁니다. 내 서재에 책을 꽂고 리뷰를 쓴 뒤 **AI 표지 만들기**를 누르면, 그 글에 어울리는 표지가 생깁니다. 같은 책을 읽은 다른 회원의 리뷰를 둘러보거나, 독서 캘린더에서 내가 언제 몇 쪽을 읽었는지 돌아볼 수 있습니다.

4차에서 만든 React 책장과 AI 표지 생성 기능을 이어받았습니다. 5차에서는 `json-server`를 **Spring Boot와 PostgreSQL**로 교체하고, 한 권의 공통 도서에 각 회원의 리뷰·표지·독서 기록을 연결했습니다.

[주요 화면](#주요-화면) · [아키텍처](#아키텍처) · [실행 방법](#실행-방법) · [API 명세](#api-명세)

## 주요 화면

각 이미지를 누르면 원본 크기로 볼 수 있습니다. 로그인부터 날짜별 독서 기록까지의 화면은 팀의 5차 프론트엔드 문서에 담았습니다. [5차 실행 화면 전체 보기](https://github.com/aivlestudy/miniproject4/blob/447b887b09e717708b56516488d853c411edc421/README.md#실행화면)

| 모두의 서재 | 내 책장 |
| --- | --- |
| [![모두의 서재에서 회원들의 책 표지와 작성자를 보여 주는 화면][public-shelf]][public-shelf] | [![내 책장에서 독서 상태와 카테고리별로 책을 찾는 화면][my-shelf]][my-shelf] |
| 읽는 중이거나 완독한 책을 둘러봅니다. 작성자 이름을 누르면 그 회원의 서재가 열립니다. | 제목·저자·리뷰로 검색하고 독서 상태와 카테고리로 거릅니다. 별점순이나 제목순으로도 정렬할 수 있습니다. |

| 책 상세와 AI 표지 | 독서 캘린더 |
| --- | --- |
| [![펼친 책에 개인 표지와 리뷰를 함께 보여 주는 상세 화면][book-detail]][book-detail] | [![날짜별 책 표지와 이달의 독서량을 보여 주는 달력][calendar]][calendar] |
| 내 리뷰로 표지를 만들거나 다시 그립니다. 별점과 독서 상태를 바꾸고 책별 기록도 확인할 수 있습니다. | 읽은 날짜에 쪽수·시간·메모를 남깁니다. 달력에서 이달의 독서량을 보고, 날짜를 누르면 그날의 기록이 열립니다. |

[public-shelf]: https://github.com/user-attachments/assets/94fad71b-2aa9-4bfb-80f0-9982d90fc2ea
[my-shelf]: https://github.com/user-attachments/assets/8533258c-5320-4053-ade9-75b829bfe54e
[book-detail]: https://github.com/user-attachments/assets/be79e55b-94a1-4b1a-a9c4-ae6749cce41d
[calendar]: https://github.com/user-attachments/assets/06236661-a8f7-441d-82b5-a5c889f37892

## 기술 스택

| 구분 | 사용 기술 | 프로젝트에서 맡은 일 |
| --- | --- | --- |
| 프론트엔드 | React 19, Vite 8, MUI, Fetch API | 서가·리뷰·캘린더 화면, 로그인 상태 관리, API 요청 |
| 백엔드 | Java 17, Spring Boot 4.2, Spring MVC, Spring Data JPA, Spring Security | REST API, JWT 인증, 서재 소유권 확인, 트랜잭션 |
| 데이터베이스 | PostgreSQL, Flyway | 도서·회원별 기록 저장, 초기 스키마 생성 |
| AI 표지 | OpenAI Images API (`gpt-image-2`), Supabase Storage | 리뷰에서 PNG 생성, PNG 파일 보관과 공개 URL 제공 |

## 아키텍처

```mermaid
flowchart LR
    UI["React<br/>회원의 브라우저"]
    API["Spring Boot<br/>localhost:8080"]
    DB[("PostgreSQL")]
    STORE["Supabase Storage"]
    AI["OpenAI Images API"]

    UI -->|"회원 · 도서 · 독서 기록"| API
    API -->|"서재 데이터 · 표지 URL"| DB
    API -->|"표지 PNG"| STORE
    API -->|"제목 · 저자 · 리뷰"| AI

    classDef client fill:#e7f4f0,stroke:#347665,color:#143e36
    classDef app fill:#eaf1fb,stroke:#53739d,color:#1f3653
    classDef external fill:#fff4df,stroke:#ac823a,color:#513a15
    class UI client
    class API app
    class DB,STORE,AI external
```

로그인한 회원의 데이터 요청은 React에서 Spring으로 갑니다. 표지 생성도 Spring이 OpenAI 키를 읽어 처리하고(로그인한 회원만), 생성된 이미지는 Spring이 회원의 서재 항목에 저장합니다. OpenAI 키는 브라우저나 프론트 서버에 두지 않습니다.

AWS 배포 구성(CloudFront, ALB, Auto Scaling, 수동 승인 파이프라인, CloudWatch·SNS 알람)과 설정 순서는 [`deploy/README.md`](deploy/README.md)에 있습니다.

### 화면 흐름

```mermaid
flowchart TB
    HOME["로그인 후 모두의 서재"]
    PICK["책 찾기"]
    FORM["별점과 리뷰 입력"]
    SHELF["내 책장"]
    DETAIL["내 책 상세"]
    MEMBER["다른 회원의 서재"]
    PUBLIC["그 회원의 리뷰"]
    CAL["독서 캘린더"]

    HOME -->|"새 책 꽂기"| PICK
    PICK -->|"새로 꽂을 책 선택 · 직접 입력"| FORM
    FORM -->|"저장"| SHELF
    SHELF -->|"책 선택"| DETAIL
    HOME -->|"작성자 선택"| MEMBER
    MEMBER -->|"책 선택"| PUBLIC
    HOME -->|"헤더에서 열기"| CAL
    CAL -->|"기록의 책 선택"| DETAIL

    classDef shelf fill:#e7f4f0,stroke:#347665,color:#143e36
    class HOME,SHELF,MEMBER shelf
```

이미 내 책장에 꽂힌 책을 검색 결과에서 선택하면 그 책의 상세 화면이 열립니다. 다른 회원의 리뷰는 읽기 전용이며, 거기서 같은 책을 내 서재에 꽂아 내 리뷰를 남길 수 있습니다.

### 소스 위치

```text
miniproject5/                         # 백엔드 저장소 · main
├── gradlew                           # Windows는 gradlew.bat
├── ERD.md                            # API와 데이터 모델 상세 명세
└── src/main/
    ├── java/com/team14/re_view/       # controller, service, repository, domain 등
    └── resources/
        ├── application.yaml          # DB 연결과 서버 설정
        └── db/migration/             # Flyway 스키마

miniproject5-frontend/                # 4차 저장소 · miniproject5 브랜치
└── my-app/
    └── src/
        ├── App.jsx                   # 화면 전환과 서재 상태
        ├── api.js                    # 서버 요청과 토큰 재발급
        └── components/               # 서가, 상세, 등록 폼, 캘린더
```

## 실행 방법

JDK 17, Node.js 22.12 이상(또는 20.19 이상의 20.x), 접속 가능한 PostgreSQL 데이터베이스를 준비합니다. AI 표지를 만들고 저장하려면 이미지 생성 권한이 있는 OpenAI API 키와 Supabase Storage 공개 버킷도 필요합니다.

### 1. 소스 준비

제출 파일을 받았다면 제출 ZIP을 풀고 그 안의 `AI_14조.zip`도 풉니다. GitHub에서 받는다면 같은 폴더에서 아래 두 명령을 실행합니다.

```bash
git clone --branch main https://github.com/aivlestudy/miniproject5.git miniproject5
git clone --branch miniproject5 https://github.com/aivlestudy/miniproject4.git miniproject5-frontend
```

아래 두 터미널은 모두 `miniproject5`와 `miniproject5-frontend`가 있는 상위 폴더에서 시작합니다.

### 2. 백엔드 실행

`miniproject5/.env`를 만듭니다. 위치는 `gradlew`와 같은 폴더입니다. 아래 값을 팀의 접속 정보로 채웁니다.

```dotenv
DB_URL=jdbc:postgresql://<DB 호스트>:<포트>/<데이터베이스 이름>
DB_USERNAME=<DB 사용자>
DB_PASSWORD=<DB 비밀번호>
JWT_SECRET=<Base64로 인코딩한 JWT 서명 키>

SUPABASE_URL=https://<프로젝트 ID>.supabase.co
SUPABASE_SECRET_KEY=<Storage 업로드 권한이 있는 서버 키>
SUPABASE_STORAGE_BUCKET=book-covers

OPENAI_API_KEY=<OpenAI 이미지 생성용 키>
```

DB 계정에는 처음 실행할 때 테이블을 만들 권한이 필요합니다. 새 JWT 서명 키는 `openssl rand -base64 32`로 만들 수 있습니다. `SUPABASE_STORAGE_BUCKET`에는 Supabase에 만들어 둔 공개 버킷의 이름을 적습니다.

첫 번째 터미널에서 백엔드를 실행합니다. Windows PowerShell에서는 두 번째 줄에 `.\gradlew.bat bootRun`을 사용합니다.

```bash
cd miniproject5
./gradlew bootRun
```

로그에 `Started ReViewApplication`이 표시되면 터미널을 열어 둡니다. 기본 API 주소는 `http://localhost:8080/api/v1`입니다.

### 3. 프론트엔드 실행

두 번째 터미널에서 실행합니다. 프론트엔드에는 `.env`가 필요 없습니다.

```bash
cd miniproject5-frontend/my-app
npm ci
npm run dev -- --port 5173 --strictPort
```

브라우저에서 `http://localhost:5173`을 열어 회원가입한 뒤 로그인합니다. 기본 설정은 로컬 백엔드의 8080 포트에 연결합니다. 백엔드 주소를 바꿨다면 `my-app/.env`에 `VITE_API_URL`을 추가하고 `/api/v1`까지 포함한 주소를 적은 뒤 Vite를 다시 실행합니다. 실제 키와 비밀번호가 담긴 `.env` 파일은 제출 ZIP에서 제외합니다.

## 미션별 설계와 구현

### 미션 1·2 · 공통 도서와 개인 서재

`bookId`는 회원들이 공유하는 책의 번호입니다. `userBookId`는 한 회원이 그 책을 자기 서재에 꽂았을 때 생기는 번호입니다. 예를 들어 두 회원이 같은 『데미안』을 골라도 두 사람의 별점과 표지는 각각의 `userBookId`에 연결됩니다.

```mermaid
erDiagram
    member ||--o{ user_book : "서재에 꽂는다"
    books ||--o{ user_book : "여러 회원이 읽는다"
    user_book ||--|| book_review : "리뷰 한 편"
    user_book ||--o{ book_calendar : "날짜별 독서 기록"
```

| 공유 범위 | 저장하는 내용 |
| --- | --- |
| 도서 정보 · `books` | 제목, 저자, ISBN, 카테고리. 같은 ISBN으로 등록하면 기존 도서를 사용합니다. |
| 회원의 서재 · `user_book` | 회원과 도서의 조합, 독서 상태, 시작일·완독일, 표지 URL |
| 리뷰와 기록 · `book_review`, `book_calendar` | 서재 항목당 한 편의 리뷰와 별점, 여러 날의 쪽수·시간·메모 |

Controller는 요청을 검증하고, Service는 소유권과 독서 상태 규칙을 적용합니다. Repository는 JPA로 PostgreSQL에 접근합니다. Flyway가 스키마를 생성하고 Hibernate가 엔티티와 스키마의 일치 여부를 검증합니다. [백엔드 ERD와 필드 명세](https://github.com/aivlestudy/miniproject5/blob/5d958a2fc9cd4f2a48a8589d66387cfe7df68740/ERD.md)

### 미션 3·4 · 조회와 서재 CRUD

`BookController`와 `BookService`가 전체 도서의 검색·상세 조회를 담당합니다. 책을 꽂거나 수정·삭제하는 요청은 `UserBookController`와 `UserBookService`가 처리합니다. 등록 시에는 기존 도서의 `bookId` 또는 직접 입력한 `newBook` 중 하나를 보냅니다. 별점은 1점부터 5점까지 선택합니다. 리뷰는 앞뒤 공백을 뺀 길이가 10자 이상 1,000자 이하여야 합니다. 수정 화면에서는 기존 값을 불러오고 리뷰·별점·독서 상태 등을 변경할 수 있습니다.

서버는 검증을 통과한 요청을 저장한 뒤 새 항목을 응답에 담습니다. 다음은 `UserBookController.create`의 본문입니다.

```java
UserBookResponse saved = userBookService.create(memberId, request);
return ResponseEntity.status(HttpStatus.CREATED).body(saved);
```

아래는 새 책을 직접 꽂는 `POST /api/v1/user-books`의 요청 본문입니다.

```json
{
  "newBook": { "title": "밤의 서재", "author": "김하늘", "category": "소설" },
  "readingStatus": "READING",
  "rating": 4,
  "content": "밤마다 도서관을 찾는 주인공의 마음이 잘 드러난다."
}
```

위 예제처럼 ISBN 없이 직접 입력하면 제목과 저자가 같아도 별개의 도서로 등록됩니다.

서버는 `201 Created`와 함께 `bookId`, `userBookId`를 반환합니다. 이후 별점만 바꾸려면 `PATCH /api/v1/user-books/{userBookId}`에 `{"rating":5}`를 보냅니다. 내 책장에서 책을 빼면 내 리뷰와 독서 기록도 함께 지워집니다. 공통 도서와 다른 회원의 리뷰는 유지됩니다.

### 미션 5·6 · 트랜잭션과 예외 처리

`UserBookService.create`는 도서 확인 또는 등록, 서재 항목 생성, 리뷰 생성을 `@Transactional`로 묶습니다. 중간에 저장이 실패하면 앞선 DB 변경도 롤백합니다. 조회에는 `@Transactional(readOnly = true)`를 적용합니다. 수정·삭제는 서재 항목의 소유자를 확인한 뒤 진행합니다.

`BookService.findById`는 도서를 찾지 못하면 `BookNotFoundException`을 발생시킵니다. `GlobalExceptionHandler`가 이를 HTTP 404로 변환합니다. 잘못된 입력에는 400, 다른 회원의 서재를 수정하는 요청에는 403을 반환합니다. 같은 회원이 이미 꽂은 도서(`bookId`)를 API로 다시 등록하면 409를 반환합니다. 요청 본문의 필드 검증에 실패하면 `fields`에 필드명과 사유를 담습니다.

다음은 `BookService.findById`의 도서 조회 코드와, 도서가 없을 때 클라이언트가 받는 응답입니다.

```java
Book book = bookRepository.findById(bookId)
        .orElseThrow(BookNotFoundException::new);
```

```json
{ "status": 404, "code": "BOOK_NOT_FOUND", "message": "도서를 찾을 수 없습니다." }
```

### 미션 7 · 리뷰로 AI 표지 만들기

책 상세에서 품질을 고르고 **AI 표지 만들기**를 누르면 두 요청이 이어집니다. 첫 번째 요청은 리뷰로 그림을 만들고, 두 번째 요청은 그 그림을 내 서재에 저장합니다.

```mermaid
sequenceDiagram
    participant R as 책 상세 · React
    participant B as Spring 서버
    participant O as OpenAI
    participant S as Storage

    R->>B: 제목·저자·리뷰와 품질 (Bearer 토큰)
    B->>O: 표지 한 장 생성 요청
    O-->>B: PNG 이미지 데이터
    B-->>R: b64Json
    R->>B: 내 서재 항목에 PNG Data URL 전송
    B->>S: PNG 파일 업로드
    S-->>B: 업로드 성공
    Note over B: PostgreSQL에 공개 URL 저장
    B-->>R: 갱신된 서재 항목과 표지 URL
```

| 단계 | 요청 | 결과 |
| --- | --- | --- |
| 생성 | Spring에 `POST /api/v1/covers/generate` | 서버의 `OPENAI_API_KEY`로 `gpt-image-2`를 호출합니다. 선택한 품질(`low`, `medium`, `high`)로 1024×1536 PNG 한 장을 받아 `b64Json`으로 반환합니다. DB를 쓰지 않아 생성을 기다리는 동안 DB 연결을 잡지 않습니다. |
| 저장 | Spring에 `PATCH /api/v1/user-books/{userBookId}` | Spring이 PNG를 검증해 Storage에 올리고 공개 URL을 `user_book.cover_image_url`에 저장합니다. React가 이 URL로 책장과 상세 화면의 표지를 갱신합니다. |

프론트엔드 `App.jsx`의 `handleGenerateCover`에서 생성 결과를 저장 요청으로 넘기는 코드입니다.

```js
const b64 = await generateCover({ title, author, content, quality })
const coverImageUrl = `data:image/png;base64,${b64}`
const saved = await updateBook(userBookId, { coverImageUrl }).catch((error) => {
  throw new Error(error.status ? error.message : '표지 저장에 실패했습니다. 잠시 후 다시 시도해 주세요.')
})
```

표지 생성도 Spring API라서 프론트엔드를 정적 파일로 빌드해 배포해도 동작합니다.

## API 명세

Spring의 기본 경로는 `http://localhost:8080/api/v1`입니다. 회원가입·로그인·토큰 재발급 외 요청에는 `Authorization: Bearer <accessToken>` 헤더를 보냅니다.

| 기능 | 메서드 | 경로 · 기본 경로 기준 |
| --- | --- | --- |
| 가입, 로그인, 토큰 재발급 | POST | `/auth/signup`, `/auth/login`, `/auth/reissue` |
| 내 정보, 회원 프로필, 회원 서재 | GET | `/members/me`, `/members/{memberId}`, `/members/{memberId}/user-books` |
| 공통 도서 검색·상세 | GET | `/books?keyword=밤&page=0&size=20`, `/books/{bookId}` |
| 내 책장 목록·책 꽂기 | GET, POST | `/user-books` |
| 내 책 상세·수정·삭제 | GET, PATCH, DELETE | `/user-books/{userBookId}` |
| 모두의 서재 | GET | `/user-books/public?page=0&size=24` |
| 책별 독서 기록 목록·작성 | GET, POST | `/user-books/{userBookId}/calendars` |
| 월별 요약·하루 기록 | GET | `/calendars/monthly?yearMonth=2026-12`, `/calendars/daily?date=2026-12-09` |
| 기록 상세·수정·삭제 | GET, PATCH, DELETE | `/calendars/{calendarId}` |

책 꽂기에 성공하면 `201`과 새 서재 항목, 내 책 삭제에 성공하면 `200`과 `{}`를 받습니다. 공통 도서의 검색·상세는 `bookId`, 리뷰 수정·표지 저장·삭제는 `userBookId`를 사용합니다.

## 역할 분담

| 이름 | 팀 역할 | 담당 업무 |
| --- | --- | --- |
| 하영웅 | 조장, PM | 백엔드 회원가입 구현, 미션 7(AI 표지) 백엔드 구현 |
| 구승율 | 발표 | 백엔드·DB 개발, 미션 5(트랜잭션), Flyway로 DB 스키마 관리, 독서 캘린더 구현, PR 검토 및 `main` 브랜치 병합 |
| 박선현 | 서기, 통합 | 프론트엔드 총괄, 미션 7(AI 표지) 프론트엔드 구현 |
| 권수현 | 검토 담당자 | 백엔드 개발, 미션 3·4(CRUD), 미션 6(예외 처리) |
| 류건우 | 타임키퍼 | AI·프론트엔드 연동, PPT 제작, OpenAI 연동 |

백엔드 기능은 기능별 브랜치에서 개발한 뒤 PR을 열고, 리뷰를 반영해 `main`에 병합했습니다.

## 트러블슈팅

### 1. 여러 팀원이 서버를 켜자 Spring이 시작되지 않았다

**증상과 원인.** 시작 로그에는 `entityManagerFactory`와 `flywayInitializer` 생성 실패가 차례로 나타났습니다. 팀이 확인한 가장 안쪽 오류는 `EMAXCONNSESSION`이었고, 로그의 `pool_size: 15`는 **팀이 사용한 Supabase 세션 모드의 연결 한도**였습니다. Flyway가 스키마를 확인하려는 시점에 사용할 DB 연결이 남아 있지 않았습니다.

**조치.** 공용 `application.yaml`에 `spring.datasource.hikari.maximum-pool-size: 3`을 설정했습니다. 팀원 4명이 각자 서버 하나를 실행하면 이 서버들이 쓰는 연결은 최대 12개입니다. 5명이 모두 3개씩 사용하면 한도 15개에 도달하므로 IDE의 DB 콘솔처럼 별도로 연 연결도 함께 계산해야 합니다. [백엔드 PR #6 · 연결 풀 설정](https://github.com/aivlestudy/miniproject5/pull/6)

### 2. 책이 늘어나자 홈의 ‘모두의 서재’가 느려졌다

**현상.** 팀에서 확인한 문제는 책이 많아질수록 홈을 열었을 때 서재가 화면에 나타나는 속도가 느려진다는 점이었습니다. 특히 표지 카드를 한꺼번에 그리면 첫 화면 아래에 있는 책까지 브라우저가 렌더링해야 합니다.

**조치.** 첫 화면을 빠르게 표시하기 위해 처음에 그리는 책을 최대 23권으로 제한했습니다. ‘새 책 꽂기’ 한 칸을 포함하면 총 24칸입니다. 남은 책은 사용자가 목록 아래의 **더 보기**를 누를 때마다 최대 24권씩 이어서 표시합니다. 검색과 카테고리 필터에 쓰는 공개 목록은 처음에 서버에서 최대 100권씩 나누어 받아 둡니다.

**확인 결과.** 모의 도서 105권으로 확인했을 때 첫 화면에는 책 카드 23개만 그려졌고, ‘더 보기’를 한 번 누르자 47개가 됐습니다. 마지막 책까지 펼치면 버튼이 사라졌습니다. [모두의 서재 조회와 더 보기 구현](https://github.com/aivlestudy/miniproject4/blob/447b887b09e717708b56516488d853c411edc421/my-app/src/components/PublicShelf.jsx#L17-L123)

### 3. 직접 입력한 완독일이 독서 캘린더에 반영되지 않았다

**원인.** 초기에는 책 등록·수정 API가 사용자가 고른 시작일과 완독일을 받지 않고, 서버가 독서 상태에 따라 날짜를 정했습니다. 월별 캘린더도 날짜별 독서 기록을 중심으로 응답해서, 쪽수나 시간을 따로 기록하지 않은 날에는 어떤 책을 완독했는지 표시할 정보가 없었습니다.

**수정과 결과.** 책 등록·수정 폼에서 고른 시작일(`startedAt`)과 완독일(`completedAt`)을 서버가 받아 저장하도록 했습니다. 월별 캘린더 API는 조회한 달과 독서 기간이 겹치는 책을 `periods`로 반환합니다. 화면은 각 책의 완독일에 **완독** 배지를 표시합니다. [날짜 저장 PR #16](https://github.com/aivlestudy/miniproject5/pull/16) · [월별 응답 PR #15](https://github.com/aivlestudy/miniproject5/pull/15) · [캘린더 표시 코드](https://github.com/aivlestudy/miniproject4/blob/447b887b09e717708b56516488d853c411edc421/my-app/src/components/CalendarPage.jsx#L227-L237)

**검증.** 날짜 수정·월별 응답 관련 백엔드 테스트 6건이 통과했습니다. 화면 검증에서는 12월 1일에 시작해 9일에 완독한 책과 비어 있는 일별 기록을 모의 응답으로 전달했습니다. 9일 달력 칸에 완독 배지가 나타났고, 날짜를 선택하면 완독한 책을 확인할 수 있었습니다.
