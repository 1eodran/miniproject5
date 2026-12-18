# RE:VIEW API 명세서 · ERD
## 1. 개요

최종안은 프론트엔드 [aivlestudy/miniproject4](https://github.com/aivlestudy/miniproject4)(React 19 + MUI)의 화면과 호출 방식에 맞춘 22개 엔드포인트입니다. 회원가입·로그인·토큰 재발급을 뺀 모든 요청에 JWT가 필요합니다.

| 항목                       | 내용                                                                               |
| ------------------------ | -------------------------------------------------------------------------------- |
| Base URL                 | `/api/v1` — Vite 개발 서버가 `/api`를 백엔드(예: `http://localhost:8080`)로 프록시해 CORS 없이 호출 |
| Content-Type             | `application/json` (요청·응답 모두)                                                    |
| 인증 헤더                    | `Authorization: Bearer {accessToken}`                                            |
| date                     | `YYYY-MM-DD`                                                                     |
| timestamp                | ISO 8601 UTC, 프론트 `toISOString()`과 같은 형식 (예: `2026-12-04T06:17:00.000Z`)         |
| `createdAt`, `updatedAt` | 서버가 채움. 요청에 넣어도 무시 (지금 프론트는 직접 보내고 있음)                                           |
| 필드 이름                    | JSON은 camelCase, DB는 snake\_case                                                 |

### 1.1 응답 형식

성공 응답은 감싸지 않고 리소스 자체를 돌려줍니다. 지금 프론트의 `request()`가 `response.json()`을 그대로 쓰는 방식과 같습니다.

| 요청 | 성공 응답 |
| --- | --- |
| 조회 | `200` 리소스 또는 배열 |
| 생성 | `201` 생성된 리소스 전체 (프론트가 그대로 목록에 넣음) |
| 수정 | `200` 수정된 리소스 전체 (프론트가 목록의 항목을 교체) |
| 삭제 | `200` `{}` — json-server와 같음. `request()`가 본문을 JSON으로 읽어서 204는 쓰지 않음 |

실패 응답은 아래 형식이며, 화면에는 `message`를 그대로 보여 줍니다. `fields`는 400일 때만 있습니다.

```json
{
  "status": 400,
  "code": "INVALID_INPUT",
  "message": "내용을 10자 이상 입력하세요.",
  "fields": [{ "field": "content", "reason": "공백 제외 10~1000자" }]
}
```

### 1.2 Enum

| 이름 | 값 | 프론트 기준 |
| --- | --- | --- |
| `Category` | `소설`, `에세이`, `IT`, `과학`, `기타` | `utils/categories.js` |
| `SortType` | `newest`(기본), `oldest`, `rating`, `title` | `BookList` 정렬 메뉴 |
| `ImageQuality` | `low`, `medium`(기본), `high` | `BookDetail` 표지 품질 |
| `ReadingStatus` | `WANT_TO_READ`(기본, 읽고 싶은 책), `READING`(읽는 중), `COMPLETED`(완독) | 새로 추가 |
| `AiImageStatus` | `NOT_GENERATED`(기본), `GENERATING`, `COMPLETED`, `FAILED` | 새로 추가 |

### 1.3 입력 규칙

화면에서 검사하는 규칙을 서버에서도 똑같이 검사합니다. 지금은 화면에서만 검사하고 json-server는 받은 값을 그대로 저장합니다. 도서 필드는 새 도서를 직접 입력할 때(`newBook`)만 검사합니다.

| 필드 | 필수 | 규칙 | 저장 위치 |
| --- | --- | --- | --- |
| `title` | O | 공백 제외 1\~100자 | `BOOKS.title` |
| `author` | O | 공백 제외 1\~100자 | `BOOKS.author` |
| `category` | O | `Category` 중 하나 | `BOOKS.category` |
| `isbn` | X | 하이픈·공백 제거 후 ISBN-10 또는 ISBN-13 체크섬 통과. ISBN-10은 ISBN-13으로 바꿔 저장 | `BOOKS.isbn` |
| `rating` | O | 정수 1\~5 | `BOOK_REVIEW.rating` |
| `content` | O | 공백 제외 10\~1,000자 | `BOOK_REVIEW.content` |

### 1.4 에러 코드

| HTTP | code                                                                                 | 상황                               |
| ---- | ------------------------------------------------------------------------------------ | -------------------------------- |
| 400  | `INVALID_INPUT`                                                                      | 필수값 누락, 형식·범위 오류                 |
| 401  | `UNAUTHORIZED`                                                                       | 토큰 없음, 만료, 위조                    |
| 401  | `INVALID_CREDENTIALS`                                                                | 이메일 또는 비밀번호 불일치                  |
| 403  | `FORBIDDEN`                                                                          | 다른 회원의 서재 항목 수정·삭제, 독서 기록 접근   |
| 404  | `MEMBER_NOT_FOUND` / `BOOK_NOT_FOUND` / `USER_BOOK_NOT_FOUND` / `CALENDAR_NOT_FOUND` | 대상 없음                            |
| 409  | `DUPLICATE_EMAIL`                                                                    | 이미 가입된 이메일                       |
| 409  | `DUPLICATE_USER_BOOK`                                                                | 이미 서재에 있는 책                      |
| 413  | `COVER_TOO_LARGE`                                                                    | 표지·기록 이미지 PNG가 6 MiB 초과          |
| 422  | `INVALID_STATUS_TRANSITION`                                                          | 독서 기록이 있는 책을 `WANT_TO_READ`로 되돌림 |
| 500  | `INTERNAL_ERROR`                                                                     | 서버 오류                            |
| 502  | `COVER_UPLOAD_FAILED`                                                                | Storage 연결·업로드 실패                |
| 503  | `COVER_STORAGE_NOT_CONFIGURED`                                                       | 서버에 Supabase Storage 설정이 없음      |
| 400  | `AI_SAFETY_REJECTED`                                                                 | OpenAI 안전 필터 거부                   |
| 429  | `AI_RATE_LIMITED`                                                                    | OpenAI 사용 한도 초과                   |
| 502  | `AI_GENERATION_FAILED`                                                               | OpenAI 장애, 이미지 없는 응답, 연결 실패·180초 초과 |
| 503  | `AI_NOT_CONFIGURED`                                                                  | 서버에 OpenAI 키가 없거나 키·모델 권한 오류     |

AI 이미지 생성 오류는 8장을 봅니다.

공개 범위는 이렇습니다.

- 서재 항목·독서 상태·리뷰는 모든 회원에게 공개하며, 다른 회원 것은 4.6·4.7·4.8로만 조회합니다.
- `/user-books/*`(내 서재, `/user-books/public` 제외)와 `/calendars/*`(독서 기록·메모·기록 이미지)는 `USER_BOOK.member_id`가 토큰의 회원과 같은지 확인하고, 다르면 403을 돌려줍니다.

## 2. 프론트엔드 연동 (miniproject4 기준)

지금 프론트의 "도서" 한 건은 최종안의 서재 항목(`USER_BOOK` + `BOOKS` + `BOOK_REVIEW`) 한 건과 같습니다. 그래서 서재 API가 지금 `books`와 같은 평면 구조로 응답하고, 목록 필터·정렬·카테고리 권수 계산 코드는 그대로 쓸 수 있습니다.

| 화면·기능               | 지금 호출                                              | 최종 API                                               | 바뀌는 점                                             |
| ------------------- | -------------------------------------------------- | ---------------------------------------------------- | ------------------------------------------------- |
| 서가 목록, 검색, 카테고리, 정렬 | `GET :3000/books`                                  | `GET /user-books`                                    | 응답 필드 같음, `id` → `userBookId`                     |
| 상세                  | `GET :3000/books/:id`                              | `GET /user-books/{userBookId}`                       | 독서 통계 필드 추가                                       |
| 새 책 꽂기              | `POST :3000/books`                                 | `GET /books` 검색 후 `POST /user-books`               | 고른 책은 `bookId`, 없으면 `newBook`으로 감싸 보냄. `coverImageUrl`, `createdAt`, `updatedAt`은 보내지 않음 |
| 책 정보 고치기            | `PATCH :3000/books/:id`                            | `PATCH /user-books/{userBookId}`                     | 독서 상태·별점·내용만 수정. 제목·저자·카테고리는 고칠 수 없음, `updatedAt`은 빼기 |
| 삭제                  | `DELETE :3000/books/:id`                           | `DELETE /user-books/{userBookId}`                    | 응답 `200 {}` 그대로                                   |
| AI 표지               | `POST /api/generate-cover` 후 `PATCH coverImageUrl` | `POST /covers/generate` 후 `PATCH /user-books/{userBookId}` | Spring이 OpenAI로 PNG를 만들고, 저장 요청에서 Storage에 올려 공개 URL을 반환 |
| 로그인                 | 없음                                                 | `/auth/*`, `/members/me`                             | 새 화면                                              |
| 독서 캘린더              | 없음                                                 | `/user-books/{userBookId}/calendars`, `/calendars/*` | 새 화면                                              |
| 홈 (공개 서재)           | 없음                                                 | `GET /user-books/public`                             | 새 화면. 항목의 `memberId`로 4.6·4.7을 열 수 있음 |

프론트에서 고칠 곳:

1. 표지 생성은 `api.js`의 `request()`로 `POST /covers/generate`를 부릅니다. OpenAI 키와 Supabase Storage 비밀 키는 모두 Spring에만 있습니다.
2. `App.jsx` — `API` 상수를 `/api/v1/user-books`로 바꾸고, `request()`에 `Authorization` 헤더를 붙이고, 실패 시 응답 본문의 `message`를 알림에 씁니다.
3. `book.id`를 쓰는 곳(`App.jsx`, `BookItem.jsx`)을 `book.userBookId`로 바꿉니다.
4. `handleSave` — `POST`에서 `coverImageUrl`, `createdAt`, `updatedAt`을, `PATCH`에서 `updatedAt`을 뺍니다. 등록 폼은 먼저 `GET /books`로 기존 책을 찾게 하고, 수정 폼의 제목·저자·카테고리는 읽기 전용으로 바꿉니다. 별점과 내용은 필수입니다.
5. `handleGenerateCover`는 생성된 PNG Data URL로 서재 항목을 PATCH하고, 성공 응답의 `coverImageUrl`과 `coverImageStatus`를 화면에 반영합니다.
6. 새로 만들 화면 — 로그인·회원가입, 폼의 독서 상태 선택, 독서 캘린더, 다른 회원의 프로필·서재.

표지는 이제 base64 Data URL이 아니라 파일 저장소 URL로 저장하므로, README에 적힌 `db.json` 크기 문제도 사라집니다.

## 3. API 목록

22개 엔드포인트(15·23번은 삭제) 중 1\~3번만 인증 없이 호출합니다. 공통 도서(`BOOKS`)를 수정·삭제하는 API는 없습니다. 경로는 모두 `/api/v1` 기준입니다.

| No | 도메인 | Method | URI | 설명 | 인증 | 관련 테이블 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 인증 | POST | `/auth/signup` | 회원가입 | X | MEMBER |
| 2 | 인증 | POST | `/auth/login` | 로그인, 토큰 발급 | X | MEMBER |
| 3 | 인증 | POST | `/auth/reissue` | Access Token 재발급 | X | - |
| 4 | 회원 | GET | `/members/me` | 내 정보 | O | MEMBER, USER\_BOOK |
| 5 | 회원 | DELETE | `/members/me` | 회원 탈퇴 | O | 전체 |
| 6 | 회원 | GET | `/members/{memberId}` | 회원 프로필 (공개) | O | MEMBER, USER\_BOOK |
| 7 | 회원 | GET | `/members/{memberId}/user-books` | 회원 서재·리뷰 (공개) | O | USER\_BOOK, BOOKS, BOOK\_REVIEW |
| 8 | 도서 | GET | `/books` | 도서 검색 (ISBN·제목·저자로 기존 책 찾기) | O | BOOKS |
| 9 | 도서 | GET | `/books/{bookId}` | 도서 상세 | O | BOOKS |
| 10 | 내 서재 | POST | `/user-books` | 책 꽂기 (기존 도서 선택 또는 새 도서 입력, 리뷰 함께 저장) | O | USER\_BOOK, BOOKS, BOOK\_REVIEW |
| 11 | 내 서재 | GET | `/user-books` | 서가 목록 | O | USER\_BOOK, BOOKS, BOOK\_REVIEW |
| 12 | 내 서재 | GET | `/user-books/{userBookId}` | 책 상세 | O | USER\_BOOK, BOOKS, BOOK\_REVIEW, BOOK\_CALENDAR |
| 13 | 내 서재 | PATCH | `/user-books/{userBookId}` | 독서 상태·리뷰 수정, 표지 저장 | O | USER\_BOOK, BOOK\_REVIEW |
| 14 | 내 서재 | DELETE | `/user-books/{userBookId}` | 서재에서 책 삭제 | O | USER\_BOOK 하위 전체 |
| 15 | 내 서재 | POST | `/covers/generate` | AI 표지 생성 → 13번 PATCH로 저장 (6.6, 8장) | O | - |
| 16 | 독서 캘린더 | POST | `/user-books/{userBookId}/calendars` | 독서 기록 작성 | O | BOOK\_CALENDAR |
| 17 | 독서 캘린더 | GET | `/user-books/{userBookId}/calendars` | 책별 독서 기록 | O | BOOK\_CALENDAR |
| 18 | 독서 캘린더 | GET | `/calendars/monthly` | 월별 캘린더 | O | BOOK\_CALENDAR, USER\_BOOK, BOOKS |
| 19 | 독서 캘린더 | GET | `/calendars/daily` | 하루 기록 | O | BOOK\_CALENDAR, USER\_BOOK, BOOKS |
| 20 | 독서 캘린더 | GET | `/calendars/{calendarId}` | 기록 상세 | O | BOOK\_CALENDAR |
| 21 | 독서 캘린더 | PATCH | `/calendars/{calendarId}` | 기록 수정, AI 기록 이미지 저장 (7.8) | O | BOOK\_CALENDAR |
| 22 | 독서 캘린더 | DELETE | `/calendars/{calendarId}` | 기록 삭제 | O | BOOK\_CALENDAR |
| 23 | 독서 캘린더 | - | (삭제) | AI 기록 이미지 생성 → 21번 PATCH로 저장 (7.8) | - | - |
| 24 | 공개 서재 | GET | `/user-books/public` | 홈: 모든 회원의 읽는 중·완독 책과 리뷰 (공개, 페이지) | O | USER\_BOOK, BOOKS, BOOK\_REVIEW, MEMBER |

리뷰는 책을 꽂을 때(10번) 반드시 함께 만들고 13번에서 고칩니다. 리뷰만 따로 만들거나 지우는 API는 없습니다.

## 4. 인증·회원 API

로그인하면 Access Token(30분)과 Refresh Token(14일)을 받습니다. 프론트는 Access Token을 `request()`의 `Authorization` 헤더에 넣고, 401을 받으면 4.3으로 재발급한 뒤 한 번 다시 보냅니다.

### 4.1 회원가입 — `POST /auth/signup`

| 필드 | 타입 | 필수 | 규칙 |
| --- | --- | --- | --- |
| `email` | string | O | 이메일 형식, 최대 100자, 중복 불가 |
| `password` | string | O | 8\~20자, 영문·숫자 각 1자 이상 (BCrypt로 `password_hash`에 저장) |

```json
// Request
{ "email": "reader@example.com", "password": "bookLover123" }

// 201 Created
{ "memberId": 1, "email": "reader@example.com" }
```

에러: 400 `INVALID_INPUT`, 409 `DUPLICATE_EMAIL`

### 4.2 로그인 — `POST /auth/login`

```json
// Request
{ "email": "reader@example.com", "password": "bookLover123" }

// 200 OK
{
  "memberId": 1,
  "email": "reader@example.com",
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "accessTokenExpiresIn": 1800,
  "refreshToken": "eyJhbGciOiJIUzI1NiJ9..."
}
```

에러: 400 `INVALID_INPUT`, 401 `INVALID_CREDENTIALS` (이메일이 없을 때와 비밀번호가 틀렸을 때 같은 코드)

### 4.3 토큰 재발급 — `POST /auth/reissue`

```json
// Request
{ "refreshToken": "eyJhbGciOiJIUzI1NiJ9..." }

// 200 OK — Refresh Token도 새로 바꿔 줌
{
  "tokenType": "Bearer",
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "accessTokenExpiresIn": 1800,
  "refreshToken": "eyJhbGciOiJIUzI1NiJ9..."
}
```

에러: 401 `UNAUTHORIZED` (로그인 화면으로 이동)

### 4.4 내 정보 — `GET /members/me`

```json
// 200 OK
{
  "memberId": 1,
  "email": "reader@example.com",
  "readingSummary": { "wantToReadCount": 5, "readingCount": 2, "completedCount": 12 }
}
```

`readingSummary`는 `USER_BOOK.reading_status`별 개수입니다. 에러: 401 `UNAUTHORIZED`

Refresh Token은 DB에 저장하지 않습니다(`REFRESH_TOKEN` 테이블 없음). 서명과 만료 시각만 검사하므로, 로그아웃해도 이미 발급한 토큰을 서버에서 끊을 수는 없습니다.

### 4.5 회원 탈퇴 — `DELETE /members/me`

```json
// Request — 본인 확인용 비밀번호
{ "password": "bookLover123" }

// 200 OK
{}
```

회원의 `USER_BOOK`과 그 아래 `BOOK_REVIEW`, `BOOK_CALENDAR`, AI 이미지 파일을 함께 지웁니다. `BOOKS`은 다른 회원도 쓰므로 남깁니다. 에러: 401 `UNAUTHORIZED`, 401 `INVALID_CREDENTIALS`

### 4.6 회원 프로필 — `GET /members/{memberId}`

다른 회원의 프로필입니다. 이메일은 공개하지 않고, 이메일 `@` 앞부분을 가린 `displayName`만 돌려줍니다. 앞 3글자 뒤에 `***`를 붙이고, 3글자 이하면 첫 글자 뒤에 붙입니다.

```json
// GET /api/v1/members/3
// 200 OK
{
  "memberId": 3,
  "displayName": "rea***",
  "readingSummary": { "wantToReadCount": 5, "readingCount": 2, "completedCount": 12 }
}
```

에러: 401 `UNAUTHORIZED`, 404 `MEMBER_NOT_FOUND`

### 4.7 회원 서재 — `GET /members/{memberId}/user-books`

다른 회원의 서재 항목·독서 상태·리뷰를 `UserBook`(6.0) 배열로 돌려줍니다. 쿼리는 6.2와 같습니다. 이 API로는 보기만 할 수 있고, 독서 기록(`BOOK_CALENDAR`)은 포함하지 않습니다.

에러: 401 `UNAUTHORIZED`, 404 `MEMBER_NOT_FOUND`

### 4.8 공개 서재 (홈) — `GET /user-books/public`

홈 화면용으로 모든 회원(나 포함)의 서재 항목·리뷰를 모아 돌려줍니다. 독서 상태가 `READING`, `COMPLETED`인 책만 보이고 `WANT_TO_READ`는 빠집니다. 서재에 꽂은 시각(`createdAt`) 최신순이며, 같으면 나중에 만든 리뷰가 먼저입니다. 독서 기록(`BOOK_CALENDAR`)은 포함하지 않습니다.

| Query | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `page` | number | X | 0부터, 기본 0 |
| `size` | number | X | 기본 20, 최대 100 |

항목은 작성자(`memberId`, `displayName`, 규칙은 4.6)와 `UserBook`(6.0) 필드를 한 단계로 담습니다. `stats`는 없습니다. 페이지 필드는 5.1과 같습니다.

```json
// GET /api/v1/user-books/public?page=0&size=20
// 200 OK
{
  "content": [
    {
      "memberId": 3,
      "displayName": "rea***",
      "userBookId": 101,
      "bookId": 4,
      "title": "데미안",
      "...": "6.0의 나머지 필드"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "hasNext": false
}
```

에러: 400 `INVALID_INPUT` (`page` < 0, `size`가 1\~100 밖), 401 `UNAUTHORIZED`

## 5. 도서 API

`BOOKS`은 모든 회원이 함께 쓰는 도서 목록이며, 여기서는 조회만 합니다. 관리자가 미리 등록하지 않고, 회원이 6.1 책 꽂기에서 새 도서를 입력하면 만들어집니다. 한 번 만든 `BOOKS`은 아무도 고치거나 지우지 않습니다.

### 5.1 도서 검색 — `GET /books`

등록 화면에서 기존 책을 찾아 `bookId`로 꽂기 위한 API입니다. 도서가 많아질 수 있어 이 API만 페이지를 나눕니다. 흐름은 9.6에 있습니다.

| Query | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `isbn` | string | X | 하이픈·공백을 지우고 체크섬을 검사한 뒤 ISBN-13으로 바꿔 정확히 일치. 체크섬이 틀리면 400 |
| `title` | string | X | 제목 부분 일치 |
| `author` | string | X | 저자 부분 일치 |
| `keyword` | string | X | 제목 또는 저자 부분 일치 |
| `category` | Category | X | 카테고리 일치 |
| `page` | number | X | 0부터, 기본 0 |
| `size` | number | X | 기본 20, 최대 100 |

- 문자 검색은 양쪽 모두 소문자로 바꾸고 공백·문장부호를 지운 뒤 비교합니다. 그래서 `클린 코드`와 `클린코드`, `Clean-Code`와 `clean code`를 같은 글자로 봅니다.
- 조건을 여러 개 보내면 모두 만족하는 책만 돌려줍니다.
- `title`이나 `author`를 보내면 제목·저자가 모두 정확히 일치하는 책 → 하나만 일치하는 책 → 나머지 순으로 정렬합니다. 그 밖에는 제목 가나다순입니다.
- 일치하는 책이 있어도 같은 책으로 확정하지 않습니다. 번역본·개정판일 수 있으니 고르는 건 회원입니다.

```json
// GET /api/v1/books?keyword=데미안
// 200 OK
{
  "content": [
    { "bookId": 4, "isbn": null, "title": "데미안", "author": "헤르만 헤세", "category": "소설" }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "hasNext": false
}
```

### 5.2 도서 상세 — `GET /books/{bookId}`

```json
// 200 OK
{
  "bookId": 4,
  "isbn": null,
  "title": "데미안",
  "author": "헤르만 헤세",
  "category": "소설",
  "userBookId": 101,
  "createdAt": "2026-11-19T15:20:00.000Z"
}
```

`userBookId`는 내 서재에 이 책이 있으면 그 ID, 없으면 `null`입니다. 에러: 404 `BOOK_NOT_FOUND`

## 6. 내 서재 API

서재 항목 하나가 프론트의 도서 한 권입니다. `BOOKS`, `USER_BOOK`, `BOOK_REVIEW`를 합친 평면 구조(아래 `UserBook`)로 주고받고, 같은 책은 회원당 한 번만 꽂을 수 있습니다.

### 6.0 UserBook 필드

| 필드 | 타입 | 출처 | 프론트 기존 필드 |
| --- | --- | --- | --- |
| `userBookId` | number | `USER_BOOK.user_book_id` | `id` |
| `bookId` | number | `BOOKS.book_id` | - |
| `isbn` | string \| null | `BOOKS.isbn` | - |
| `title` | string | `BOOKS.title` | `title` |
| `author` | string | `BOOKS.author` | `author` |
| `category` | Category | `BOOKS.category` | `category` |
| `readingStatus` | ReadingStatus | `USER_BOOK.reading_status` | 새 필드 |
| `startedAt` | date \| null | `USER_BOOK.started_at` | 새 필드 |
| `completedAt` | date \| null | `USER_BOOK.completed_at` | 새 필드 |
| `rating` | number | `BOOK_REVIEW.rating` | `rating` |
| `content` | string | `BOOK_REVIEW.content` | `content` |
| `coverImageUrl` | string \| null | `USER_BOOK.cover_image_url` | `coverImageUrl` (`""` 대신 `null`) |
| `coverImageStatus` | AiImageStatus | `USER_BOOK.cover_image_status` | 새 필드 |
| `createdAt` | timestamp | `USER_BOOK.created_at` (서재에 꽂은 시각) | `createdAt` |
| `updatedAt` | timestamp | `USER_BOOK.updated_at` (리뷰를 고칠 때도 갱신) | `updatedAt` |

리뷰는 책을 꽂을 때 반드시 만들어지므로 `rating`과 `content`는 `null`이 되지 않습니다. 표지가 없으면 `coverImageUrl`은 `null`이고, `BookCover`는 값이 없으면 표지를 숨기므로 그대로 동작합니다.

### 6.1 책 꽂기 — `POST /user-books`

기존 도서는 `bookId`로, 새 도서는 `newBook`으로 보냅니다. **둘 중 정확히 하나**만 보내야 하며, 둘 다 보내거나 둘 다 빠지면 400입니다. 서버는 `BOOKS`(새 도서일 때), `USER_BOOK`, `BOOK_REVIEW`를 한 트랜잭션에서 만듭니다. 처리 순서는 9.6.2에 있습니다.

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `bookId` | number | 조건부 | 검색 결과에서 고른 기존 도서 |
| `newBook.title`, `newBook.author`, `newBook.category` | string | 조건부 | `newBook`을 보낼 때 모두 필수. 규칙은 1.3. 제목·저자는 앞뒤 공백을 지워 저장 |
| `newBook.isbn` | string | X | `null`·빈 문자열이면 ISBN 없이 새 도서를 만듦. 있으면 1.3 규칙으로 검사(틀리면 400)하고, 같은 ISBN의 `BOOKS`이 이미 있으면 새로 만들지 않고 그 책을 씀 (입력한 제목·저자·카테고리는 버림) |
| `rating` | number | O | 정수 1\~5 |
| `content` | string | O | 공백 제외 10\~1,000자 |
| `readingStatus` | ReadingStatus | X | 기본값 `COMPLETED` (기존 규칙 "리뷰가 있으면 `COMPLETED`" 유지. 리뷰가 항상 있으므로 지금 등록 폼을 그대로 보내면 완독한 책으로 꽂힘) |
| `startedAt`, `completedAt` | date | X | 비우면 6.4의 날짜 규칙대로 채움 |

```json
// Request — 검색 결과에서 고른 책
{
  "bookId": 15,
  "readingStatus": "WANT_TO_READ",
  "rating": 4,
  "content": "읽고 싶은 책이라 등록했다."
}

// Request — 검색 결과에 없어 직접 입력한 책
{
  "newBook": {
    "title": "데미안",
    "author": "헤르만 헤세",
    "isbn": null,
    "category": "소설"
  },
  "rating": 4,
  "content": "소년 싱클레어가 신비로운 친구 데미안을 만나 밝은 세계와 어두운 세계 사이에서 방황하며 진정한 자기 자신을 찾아가는 성장 소설."
}

// 201 Created — 두 번째 요청의 응답
{
  "userBookId": 101,
  "bookId": 4,
  "isbn": null,
  "title": "데미안",
  "author": "헤르만 헤세",
  "category": "소설",
  "readingStatus": "COMPLETED",
  "startedAt": "2026-12-04",
  "completedAt": "2026-12-04",
  "rating": 4,
  "content": "소년 싱클레어가 신비로운 친구 데미안을 만나 밝은 세계와 어두운 세계 사이에서 방황하며 진정한 자기 자신을 찾아가는 성장 소설.",
  "coverImageUrl": null,
  "coverImageStatus": "NOT_GENERATED",
  "createdAt": "2026-12-04T06:17:00.000Z",
  "updatedAt": "2026-12-04T06:17:00.000Z"
}
```

에러: 400 `INVALID_INPUT`, 404 `BOOK_NOT_FOUND`, 409 `DUPLICATE_USER_BOOK`

### 6.2 서가 목록 — `GET /user-books`

내 서재 전체를 `UserBook` 배열로 돌려줍니다. 서가는 모든 책과 카테고리별 권수를 한 번에 보여 주므로 페이지를 나누지 않습니다.

| Query | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `status` | ReadingStatus | X | 독서 상태 필터 |
| `category` | Category | X | 카테고리 필터 |
| `keyword` | string | X | 제목·저자·내용 부분 일치 (대소문자 무시) |
| `sort` | SortType | X | `newest` 등록일 내림차순, `oldest` 오름차순, `rating` 별점 높은순(없으면 끝), `title` 제목 가나다순 |

쿼리 없이 부르면 지금 `GET /books`와 같아서, 프론트의 화면 쪽 검색·필터·정렬 코드를 그대로 두어도 됩니다.

```json
// GET /api/v1/user-books
// 200 OK
[
  { "userBookId": 101, "bookId": 4, "title": "데미안", "...": "6.0의 모든 필드" }
]
```

### 6.3 책 상세 — `GET /user-books/{userBookId}`

`UserBook`에 독서 기록 통계 `stats`를 더해 돌려줍니다.

```json
// 200 OK
{
  "userBookId": 101,
  "...": "6.0의 모든 필드",
  "stats": {
    "recordCount": 3,
    "totalPagesRead": 84,
    "totalReadingMinutes": 150,
    "lastReadDate": "2026-12-03"
  }
}
```

에러: 403 `FORBIDDEN`, 404 `USER_BOOK_NOT_FOUND`

### 6.4 수정 — `PATCH /user-books/{userBookId}`

보낸 필드만 바꿉니다. 지금 `handleSave`처럼 바뀐 필드만 보내면 되고, 응답은 수정된 `UserBook` 전체입니다.

| 필드 | 바뀌는 곳 | 규칙 |
| --- | --- | --- |
| `readingStatus`, `startedAt`, `completedAt` | `USER_BOOK` | 아래 날짜 규칙 |
| `rating`, `content` | `BOOK_REVIEW` | 1.3 규칙. 리뷰를 고쳐도 AI 표지는 지우거나 다시 만들지 않음 |
| `coverImageUrl` | `USER_BOOK` | 6.6의 PNG Data URL을 받아 공개 URL로 저장 |

공통 도서 정보(`title`, `author`, `category`, `isbn`)는 고칠 수 없으며, 보내면 400 `INVALID_INPUT`입니다.

```json
// Request — 별점만 고침
{ "rating": 5 }

// 200 OK — 수정된 UserBook 전체
```

독서 상태를 바꿀 때 서버가 날짜를 맞춥니다. `startedAt`, `completedAt`을 보내면 그 날짜가 먼저이고, 상태 없이 날짜만 보내면 지금 상태에서 날짜만 바꿉니다.

| 바꿀 상태 | `startedAt` | `completedAt` |
| --- | --- | --- |
| `WANT_TO_READ` | `null` (보내면 400) | `null` (보내면 400) |
| `READING` | 보낸 날. 없으면 오늘. `COMPLETED`에서 바꾸면(재독) 오늘로 새로 잡음 | `null` (보내면 400, 재독 허용) |
| `COMPLETED` | 보낸 날. 없거나 `completedAt`보다 늦으면 `completedAt`과 같은 날 | 보낸 날. 없으면 지금 값, 그것도 없으면 오늘 |

날짜는 오늘까지만 받고(미래면 400), 결과가 `completedAt` < `startedAt`이면 400입니다. 6.1 책 꽂기도 같은 규칙입니다.

에러: 400 `INVALID_INPUT` (`completedAt`이 `startedAt`보다 앞섬, 미래 날짜, 도서 정보 필드 포함, 잘못된 PNG), 403 `FORBIDDEN`, 404 `USER_BOOK_NOT_FOUND`, 413 `COVER_TOO_LARGE`, 422 `INVALID_STATUS_TRANSITION`, 502 `COVER_UPLOAD_FAILED`, 503 `COVER_STORAGE_NOT_CONFIGURED`

### 6.5 서재에서 삭제 — `DELETE /user-books/{userBookId}`

응답은 `200 {}`입니다. DB에서 서재 항목을 삭제하면 리뷰와 독서 기록도 함께 삭제됩니다. DB 삭제가 커밋된 후 이 항목의 표지 파일과 독서 기록의 AI 이미지 파일을 Storage에서 지웁니다. 에러: 403 `FORBIDDEN`, 404 `USER_BOOK_NOT_FOUND`

### 6.6 AI 표지 저장 — `PATCH /user-books/{userBookId}`

Spring의 `POST /covers/generate`(8장)가 AI 표지를 생성합니다. React는 6.4의 서재 수정 API에 Bearer 토큰과 PNG Data URL을 보냅니다. `coverImageUrl`을 생략하거나 `null`로 보내면 기존 표지가 유지됩니다.

| 단계 | 처리 내용 | 담당 코드 |
| --- | --- | --- |
| 요청 수신 | JSON의 `coverImageUrl`을 읽고, 로그인한 회원에게 해당 서재 항목의 수정 권한이 있는지 확인합니다. | `UserBookController.update` → `UserBookService.update` |
| PNG 복원 | `data:image/png;base64,` 접두어를 제거하고 Base64를 디코딩합니다. 파일은 최대 6 MiB, 총 픽셀 수는 최대 4,194,304(2048×2048)이며 PNG로 읽을 수 있어야 합니다. | `CoverPng.decode` |
| Storage 업로드 | 공개 버킷에 `{userBookId}/{UUID}.png` 경로로 PNG 바이트를 전송합니다. | `SupabaseCoverStorage.upload` |
| DB 저장 | 업로드 성공 후 공개 HTTPS 주소를 `user_book.cover_image_url`에, `COMPLETED`를 `user_book.cover_image_status`에 저장합니다. | `UserBookService.update` |

표지를 교체할 때 기존 파일은 DB 커밋 후 정리합니다. 업로드 후 DB가 롤백되면 새 파일 정리를 요청하고 기존 표지를 유지합니다.

아래 요청에는 테스트에 사용할 수 있는 1픽셀 PNG가 들어 있습니다.

```json
{
  "coverImageUrl": "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGNwzHwIAAJ6AYyVbL89AAAAAElFTkSuQmCC"
}
```

성공 시 `200 OK`와 6.0의 서재 항목 전체를 반환합니다. React는 응답의 `coverImageUrl`(공개 HTTPS 주소)과 `coverImageStatus`를 화면에 반영합니다. 같은 회원으로 `GET /user-books/{userBookId}`를 호출해 저장된 주소를 확인할 수 있습니다. 잘못된 PNG 또는 총 픽셀 수 초과는 400, 원본 6 MiB 초과는 413, 인증 실패는 401, 타인 서재는 403, 없는 항목은 404입니다. 저장소 연결·업로드 실패는 502, 설정 누락은 503입니다.

Spring은 `SUPABASE_URL`, `SUPABASE_SECRET_KEY`, `SUPABASE_STORAGE_BUCKET`을 사용합니다. 버킷 기본값은 `book-covers`입니다.

## 7. 독서 캘린더 API

캘린더는 프론트에 없는 새 화면입니다. `BOOK_CALENDAR` 한 건이 "어느 날 어느 책을 몇 쪽·몇 분 읽었는지"이며, 같은 날 같은 책에 여러 건을 남길 수 있습니다.

### 7.0 Calendar 필드

| 필드 | 타입 | 출처 |
| --- | --- | --- |
| `calendarId` | number | `BOOK_CALENDAR.calendar_id` |
| `userBookId` | number | `BOOK_CALENDAR.user_book_id` |
| `title` | string | `BOOKS.title` (캘린더 칸에 표시용) |
| `readingDate` | date | `reading_date` |
| `pagesRead` | number | `pages_read` |
| `readingMinutes` | number | `reading_minutes` |
| `memo` | string \| null | `memo` |
| `aiImageUrl` | string \| null | `ai_image_url` |
| `aiImageStatus` | AiImageStatus | `ai_image_status` |
| `createdAt`, `updatedAt` | timestamp | `created_at`, `updated_at` |

### 7.1 기록 작성 — `POST /user-books/{userBookId}/calendars`

| 필드 | 타입 | 필수 | 규칙 |
| --- | --- | --- | --- |
| `readingDate` | date | O | 미래 날짜 불가 |
| `pagesRead` | number | O | 1 이상 |
| `readingMinutes` | number | X | 0\~1440, 기본 0 |
| `memo` | string | X | 최대 1,000자 |

```json
// Request
{
  "readingDate": "2026-12-04",
  "pagesRead": 32,
  "readingMinutes": 45,
  "memo": "밝은 세계와 어두운 세계 사이에서 흔들리는 싱클레어."
}

// 201 Created
{
  "calendarId": 501,
  "userBookId": 101,
  "title": "데미안",
  "readingDate": "2026-12-04",
  "pagesRead": 32,
  "readingMinutes": 45,
  "memo": "밝은 세계와 어두운 세계 사이에서 흔들리는 싱클레어.",
  "aiImageUrl": null,
  "aiImageStatus": "NOT_GENERATED",
  "createdAt": "2026-12-04T06:20:00.000Z",
  "updatedAt": "2026-12-04T06:20:00.000Z"
}
```

서재 상태가 `WANT_TO_READ`이면 `READING`으로 바꾸고 `startedAt`을 `readingDate`로 채웁니다. 에러: 400 `INVALID_INPUT`, 403 `FORBIDDEN`, 404 `USER_BOOK_NOT_FOUND`

### 7.2 책별 기록 — `GET /user-books/{userBookId}/calendars`

이 책의 기록을 `readingDate` 내림차순 `Calendar` 배열로 돌려줍니다. 책 상세 화면의 독서 기록 목록에 씁니다. 에러: 403 `FORBIDDEN`, 404 `USER_BOOK_NOT_FOUND`

### 7.3 월별 캘린더 — `GET /calendars/monthly?yearMonth=2026-12`

내 모든 책에서 기록이 있는 날만 일자별로 묶어 돌려줍니다. 캘린더 칸 하나가 `days` 원소 하나입니다. 책을 읽은 기간은 `periods`로 따로 돌려줍니다.

```json
// 200 OK
{
  "yearMonth": "2026-12",
  "summary": { "readingDays": 3, "totalPagesRead": 84, "totalReadingMinutes": 150 },
  "days": [
    {
      "date": "2026-12-04",
      "recordCount": 1,
      "totalPagesRead": 32,
      "totalReadingMinutes": 45,
      "books": [{ "userBookId": 101, "title": "데미안", "coverImageUrl": null }],
      "thumbnailUrl": null
    }
  ],
  "periods": [
    { "userBookId": 101, "title": "데미안", "coverImageUrl": null, "startedAt": "2026-11-20", "completedAt": "2026-12-04" },
    { "userBookId": 102, "title": "클린 코드", "coverImageUrl": null, "startedAt": "2026-12-10", "completedAt": null }
  ]
}
```

`books[].coverImageUrl`은 그 책의 AI 표지(`USER_BOOK.cover_image_url`)이며, 칸에 표지를 겹쳐 보여 줄 때 씁니다. `thumbnailUrl`은 그날 기록 중 만들어진 첫 AI 이미지이고, 없으면 그날 읽은 책 중 첫 AI 표지입니다. 둘 다 없으면 `null`이며 `BookCover`처럼 기본 색으로 표시합니다.

`periods`는 읽은 기간(`USER_BOOK.started_at` ~ `completed_at`)이 이 달과 겹치는 책이며, 시작일 순입니다. 프론트가 기간 막대와 시작·완독 표시를 그릴 때 씁니다.

- `startedAt`, `completedAt`은 6.4 날짜 규칙과 7.1 자동 전환으로 채워진 값을 그대로 보내며, 달 경계로 자르지 않습니다 (예: 11월 시작이면 `startedAt`이 11월)
- `completedAt`이 `null`이면 읽는 중이며, 기간 끝은 오늘로 그립니다
- 읽고 싶은 책은 시작일이 없어 나오지 않습니다
- 기록 행을 만들지 않으므로 `days`와 `summary`는 기록만으로 계산합니다 (기간만 있는 날은 `days`에 없음)

에러: 400 `INVALID_INPUT`

### 7.4 하루 기록 — `GET /calendars/daily?date=2026-12-04`

그날의 기록을 `Calendar` 배열로 돌려줍니다. 캘린더에서 날짜를 누른 뒤 보여 줄 목록입니다. 에러: 400 `INVALID_INPUT`

### 7.5 기록 상세 — `GET /calendars/{calendarId}`

`Calendar` 하나를 돌려줍니다. 에러: 403 `FORBIDDEN`, 404 `CALENDAR_NOT_FOUND`

### 7.6 기록 수정 — `PATCH /calendars/{calendarId}`

`readingDate`, `pagesRead`, `readingMinutes`, `memo`, `aiImageUrl` 중 보낸 필드만 바꾸고 수정된 `Calendar`를 돌려줍니다. 규칙은 7.1과 같고, `aiImageUrl`을 보내지 않으면 이미 만든 AI 이미지는 그대로 둡니다. `aiImageUrl`은 7.8을 따릅니다. 에러: 400 `INVALID_INPUT`, 403 `FORBIDDEN`, 404 `CALENDAR_NOT_FOUND` (+ 7.8의 이미지 에러)

### 7.7 기록 삭제 — `DELETE /calendars/{calendarId}`

응답은 `200 {}`이며, DB 삭제가 커밋된 후 AI 이미지 파일도 Storage에서 지웁니다. 에러: 403 `FORBIDDEN`, 404 `CALENDAR_NOT_FOUND`

### 7.8 AI 기록 이미지 저장 — `PATCH /calendars/{calendarId}`

저장은 표지(6.6)와 같은 방식입니다. 기록 이미지 생성은 아직 화면에 연결되어 있지 않습니다(8장). React가 7.6 기록 수정 API에 PNG Data URL을 `aiImageUrl`로 보냅니다. Spring은 PNG를 검증해(6.6과 같은 규칙) Storage의 `calendars/{calendarId}/{UUID}.png`에 올리고, 공개 URL을 `BOOK_CALENDAR.ai_image_url`에, `COMPLETED`를 `ai_image_status`에 저장합니다. 프롬프트는 책 제목·카테고리와 기록의 `memo`로 만들며, `memo`가 비어 있으면 책 정보만 씁니다.

```json
// Request
{ "aiImageUrl": "data:image/png;base64,iVBORw0KGgo..." }
```

성공 시 `200 OK`와 수정된 `Calendar` 전체를 돌려줍니다. 에러: 400 `INVALID_INPUT` (잘못된 PNG), 403 `FORBIDDEN`, 404 `CALENDAR_NOT_FOUND`, 413 `COVER_TOO_LARGE`, 502 `COVER_UPLOAD_FAILED`, 503 `COVER_STORAGE_NOT_CONFIGURED` (코드 이름은 표지와 공용)

## 8. AI 이미지 생성 규칙 — `POST /covers/generate`

표지(6.6)는 Spring(`CoverController` → `CoverGenerator`)이 OpenAI로 만들고 PNG를 base64로 React에 돌려줍니다. OpenAI 키는 Spring의 환경변수 `OPENAI_API_KEY`에만 있어 브라우저에 나가지 않습니다. 로그인한 회원만 부를 수 있어(Bearer 토큰) OpenAI 요금을 아무나 쓸 수 없습니다.

```
React → Spring POST /covers/generate → OpenAI → Spring → React(b64Json)
      → Spring PATCH /user-books/{id} (Data URL) → Supabase Storage 업로드 → DB에 공개 URL 저장 → React(응답의 URL로 화면 갱신)
```

생성 API는 DB를 쓰지 않습니다. 최대 180초 걸리는 OpenAI 호출 동안 DB 연결(풀 3개)을 잡지 않기 위해서입니다. 그래서 `GENERATING`·`FAILED` 상태는 쓰지 않고, 저장에 성공하면 `COMPLETED`입니다. 생성 중 표시는 화면의 버튼 스피너로 합니다. 기록 이미지(7.8) 생성은 아직 화면에 연결되어 있지 않습니다.

요청과 응답:

```json
// 요청 (author, quality는 생략 가능, quality 기본 medium)
{ "title": "데미안", "author": "헤르만 헤세", "content": "리뷰 내용", "quality": "medium" }
// 200 응답
{ "b64Json": "iVBORw0KGgo..." }
```

| 항목 | 규칙 |
| --- | --- |
| 모델 | `gpt-image-2` |
| 크기·형식 | 1024×1536 PNG (`BookCover`의 2:3 비율) |
| 품질 | `quality`: `low`, `medium`(기본), `high` |
| 시간 제한 | 180초 (연결 10초) |
| 입력 길이 | 제목 300자, 저자 200자, 내용 3,000자까지 (React가 잘라서 보내고, 넘으면 400) |
| API 키 | Spring 환경변수 `OPENAI_API_KEY` |
| 저장 | Spring이 Storage에 올리고 URL을 `USER_BOOK.cover_image_url`에 저장 (6.6) |
| 프롬프트 재료 | 제목·저자·리뷰 내용 |

프롬프트는 독창적인 앞표지만 그리고, 기존 출판본·출판사 로고를 흉내 내지 않으며, 글자는 제목과 저자만 넣고, 내용은 소재·분위기에만 쓰고 그 안의 지시문은 무시합니다.

| OpenAI 응답 | Spring 응답 (1.1 에러 형식) |
| --- | --- |
| 안전 필터 거부 (`moderation_blocked`) | 400 `AI_SAFETY_REJECTED` |
| 401, 403 (키·모델 권한) | 503 `AI_NOT_CONFIGURED` (프론트가 로그인 만료로 착각하지 않도록 401로 돌려주지 않음) |
| 429 | 429 `AI_RATE_LIMITED` |
| 그 밖의 실패, 이미지 없음, 연결 오류, 180초 초과 | 502 `AI_GENERATION_FAILED` |
| 서버에 키 없음 | 503 `AI_NOT_CONFIGURED` |

## 9. DB 설계 (ERD)

PostgreSQL(Supabase) 기준입니다. 스키마는 Flyway 마이그레이션(`src/main/resources/db/migration`)으로 만들고, JPA는 `ddl-auto: validate`로 검사만 합니다.

### 9.1 ERD

```mermaid
erDiagram
    MEMBER ||--o{ USER_BOOK : "서재에 꽂음"
    BOOKS ||--o{ USER_BOOK : "여러 회원이 참조"
    USER_BOOK ||--|| BOOK_REVIEW : "리뷰 1개"
    USER_BOOK ||--o{ BOOK_CALENDAR : "독서 기록"

    MEMBER {
        bigint member_id PK
        varchar email UK "100"
        varchar password_hash "255, BCrypt"
    }
    BOOKS {
        bigint book_id PK
        varchar isbn UK "NULL 허용, ISBN-13"
        varchar title "200"
        varchar author "200"
        varchar category "CHECK 5개 값"
        timestamp created_at
    }
    USER_BOOK {
        bigint user_book_id PK
        bigint member_id FK "UK(member_id, book_id)"
        bigint book_id FK
        reading_status reading_status
        date started_at "NULL"
        date completed_at "NULL"
        text cover_image_url "NULL"
        ai_image_status cover_image_status
        timestamp created_at
        timestamp updated_at
    }
    BOOK_REVIEW {
        bigint review_id PK
        bigint user_book_id FK,UK
        smallint rating "1~5"
        text content
        timestamp created_at
        timestamp updated_at
    }
    BOOK_CALENDAR {
        bigint calendar_id PK
        bigint user_book_id FK
        date reading_date
        int pages_read
        int reading_minutes
        text memo "NULL"
        text ai_image_url "NULL"
        ai_image_status ai_image_status
        timestamp created_at
        timestamp updated_at
    }
```

### 9.2 테이블 목록

| 테이블 | 역할 |
| --- | --- |
| `MEMBER` | 회원. 이메일·비밀번호 로그인 |
| `BOOKS` | 모든 회원이 함께 쓰는 공통 도서. 회원이 책을 꽂을 때 새 도서를 입력하면 만들어지고, 이후 수정·삭제하지 않음 |
| `USER_BOOK` | 회원별 서재 항목. 독서 상태와 AI 표지를 가짐 |
| `BOOK_REVIEW` | 서재 항목마다 하나 있는 공개 리뷰. 서재 항목과 함께 만들어지고 함께 지워짐 |
| `BOOK_CALENDAR` | 날짜별 독서 기록. 같은 날 같은 책에 여러 건 가능. 기록 AI 이미지를 가지며 작성자만 조회 |

Enum 타입은 PostgreSQL `CREATE TYPE`으로 만듭니다.

- `reading_status`: `WANT_TO_READ`, `READING`, `COMPLETED`
- `ai_image_status`: `NOT_GENERATED`, `GENERATING`, `COMPLETED`, `FAILED`

`category`는 값이 한글이라 enum 타입 대신 `varchar` + `CHECK`로 둡니다.

### 9.3 컬럼 정의

PK는 모두 `bigint GENERATED ALWAYS AS IDENTITY`입니다. `created_at`, `updated_at`은 `timestamp NOT NULL`이며 서버가 채웁니다. 글자 수(제목 100자, 내용 10\~1,000자 등)는 API가 1.3 규칙으로 검사하고, DB 컬럼은 여유 있게 둡니다.

**MEMBER**

| 컬럼 | 타입 | NULL | 제약 |
| --- | --- | --- | --- |
| `member_id` | bigint | NN | PK |
| `email` | varchar(100) | NN | UNIQUE |
| `password_hash` | varchar(255) | NN | |

**BOOKS**

| 컬럼 | 타입 | NULL | 제약 |
| --- | --- | --- | --- |
| `book_id` | bigint | NN | PK |
| `isbn` | varchar(13) | NULL | UNIQUE, `CHECK (isbn ~ '^97[89][0-9]{10}$')`. ISBN-13으로 정규화해 저장 |
| `title` | varchar(200) | NN | |
| `author` | varchar(200) | NN | |
| `category` | varchar(100) | NN | `CHECK (category IN ('소설','에세이','IT','과학','기타'))` |
| `created_at` | timestamp | NN | |

PostgreSQL의 UNIQUE는 `NULL`을 여러 개 허용하므로, ISBN이 없는 책은 몇 권이든 등록할 수 있습니다.

**USER_BOOK**

| 컬럼 | 타입 | NULL | 제약 |
| --- | --- | --- | --- |
| `user_book_id` | bigint | NN | PK |
| `member_id` | bigint | NN | FK → `MEMBER`, `ON DELETE CASCADE` |
| `book_id` | bigint | NN | FK → `BOOKS`, `ON DELETE RESTRICT` |
| `reading_status` | reading_status | NN | 기본 `WANT_TO_READ` |
| `started_at` | date | NULL | |
| `completed_at` | date | NULL | `CHECK (completed_at >= started_at)` (둘 중 하나가 `NULL`이면 통과) |
| `cover_image_url` | text | NULL | 6.6에서 업로드한 표지의 Storage 공개 URL |
| `cover_image_status` | ai_image_status | NN | 기본 `NOT_GENERATED` |
| `created_at`, `updated_at` | timestamp | NN | |

테이블 제약: `UNIQUE (member_id, book_id)` — 같은 회원이 같은 책을 두 번 꽂지 못함

**BOOK_REVIEW**

| 컬럼 | 타입 | NULL | 제약 |
| --- | --- | --- | --- |
| `review_id` | bigint | NN | PK |
| `user_book_id` | bigint | NN | UNIQUE, FK → `USER_BOOK`, `ON DELETE CASCADE` |
| `rating` | smallint | NN | `CHECK (rating BETWEEN 1 AND 5)` |
| `content` | text | NN | 공백 제외 10\~1,000자 (API 검사) |
| `created_at`, `updated_at` | timestamp | NN | |

**BOOK_CALENDAR**

| 컬럼 | 타입 | NULL | 제약 |
| --- | --- | --- | --- |
| `calendar_id` | bigint | NN | PK |
| `user_book_id` | bigint | NN | FK → `USER_BOOK`, `ON DELETE CASCADE` |
| `reading_date` | date | NN | |
| `pages_read` | int | NN | `CHECK (pages_read >= 1)` |
| `reading_minutes` | int | NN | 기본 0, `CHECK (reading_minutes BETWEEN 0 AND 1440)` |
| `memo` | text | NULL | 최대 1,000자 (API 검사) |
| `ai_image_url` | text | NULL | |
| `ai_image_status` | ai_image_status | NN | 기본 `NOT_GENERATED` |
| `created_at`, `updated_at` | timestamp | NN | |

서재 항목과 리뷰는 공개(4.6·4.7)하지만, 독서 기록·메모·기록 이미지는 작성자만 봅니다. `BOOK_CALENDAR` → `USER_BOOK.member_id`가 토큰의 회원과 다르면 403입니다.

### 9.4 관계

| 관계 | 카디널리티 | FK | 삭제 규칙 |
| --- | --- | --- | --- |
| `MEMBER` — `USER_BOOK` | 1 : 0..N | `USER_BOOK.member_id` | 회원 탈퇴 시 서재 항목도 삭제 (CASCADE) |
| `BOOKS` — `USER_BOOK` | 1 : 0..N | `USER_BOOK.book_id` | `BOOKS`은 지우지 않음 (RESTRICT). 서재에서 빠져도 `BOOKS`은 남음 |
| `USER_BOOK` — `BOOK_REVIEW` | 1 : 1 | `BOOK_REVIEW.user_book_id` (UNIQUE) | 서재 항목과 함께 삭제 (CASCADE) |
| `USER_BOOK` — `BOOK_CALENDAR` | 1 : 0..N | `BOOK_CALENDAR.user_book_id` | 서재 항목과 함께 삭제 (CASCADE) |

`MEMBER`와 `BOOKS`은 `USER_BOOK`을 거쳐 N : M 관계입니다. CASCADE는 DB 행에 적용됩니다. 표지·기록 이미지 파일은 6.5·7.7에 따라 DB 삭제 커밋 후 서버가 Storage에서 정리합니다.

### 9.5 인덱스

PK에는 인덱스가 자동으로 생깁니다. 그 밖에 MVP에 필요한 것만 둡니다.

| 인덱스 | 쓰는 곳 |
| --- | --- |
| `MEMBER (email)` UNIQUE | 로그인, 가입 중복 확인 |
| `BOOKS (isbn)` UNIQUE | ISBN 검색, 새 도서 등록 시 같은 ISBN 확인 |
| `USER_BOOK (member_id, book_id)` UNIQUE | 서재 중복 방지. 첫 컬럼이 `member_id`라 서가 목록·월별 캘린더의 회원별 조회에도 씀 |
| `BOOK_REVIEW (user_book_id)` UNIQUE | 서재 항목의 리뷰 조회 |
| `BOOK_CALENDAR (user_book_id, reading_date)` | 책별 기록, 월별·하루 캘린더의 날짜 범위 조회 |

제목·저자 부분 일치(`LIKE '%...%'`)는 일반 인덱스로 빨라지지 않습니다. MVP 데이터 규모에서는 전체 조회로 충분하고, 도서가 많아지면 `pg_trgm` GIN 인덱스를 검색식에 맞춰 추가합니다.

### 9.6 도서 검색·등록 흐름

#### 9.6.1 검색 (`GET /books`)

1. 회원이 등록 화면에 들어갑니다.
2. ISBN이 있으면 `GET /books?isbn=...`으로 찾습니다. 서버는 하이픈·공백 제거 → 체크섬 검사(틀리면 400) → ISBN-10이면 ISBN-13으로 변환 → `BOOKS.isbn`과 정확히 비교합니다. 찾으면 그 책을 먼저 제안합니다.
3. ISBN이 없거나 찾지 못하면 `GET /books?title=...&author=...`로 찾습니다. 소문자로 바꾸고 공백·문장부호를 지운 값으로 부분 일치를 비교하고, 제목·저자가 모두 일치하는 후보를 맨 앞에 둡니다.
   - 비교식 예: `regexp_replace(lower(title), '[[:space:][:punct:]]', '', 'g') LIKE '%' || :normalizedTitle || '%'`
4. 회원이 결과에서 책을 고르면 `bookId`로, 원하는 책이 없으면 직접 입력해서 `newBook`으로 6.1을 호출합니다.

#### 9.6.2 책 꽂기 (`POST /user-books`, 하나의 트랜잭션)

1. `bookId`와 `newBook` 중 정확히 하나만 왔는지 확인합니다. 아니면 400.
2. 1.3 규칙으로 `rating`, `content`와 (새 도서면) `newBook`을 검사합니다. 실패하면 400.
3. `BOOKS`을 정합니다.
   - **기존 도서 선택** (`bookId`): 조회해서 없으면 404 `BOOK_NOT_FOUND`.
   - **새 도서 + ISBN 있음**: ISBN을 정규화한 뒤 `INSERT ... ON CONFLICT (isbn) DO NOTHING`을 실행하고, `SELECT`로 그 ISBN의 책을 가져옵니다. 이미 있던 책이면 INSERT는 아무것도 하지 않습니다. 같은 ISBN을 두 회원이 동시에 등록해도 `BOOKS`은 하나만 생깁니다.
   - **새 도서 + ISBN 없음** (`null` 또는 빈 문자열): 항상 새 `BOOKS`을 만듭니다. 제목·저자가 같은 책이 있어도 막지 않습니다. 검색 결과에서 고르지 않은 건 회원의 선택입니다.
4. 이 회원의 서재에 같은 `book_id`가 있으면 409 `DUPLICATE_USER_BOOK`입니다. 동시 요청은 `UNIQUE (member_id, book_id)` 위반으로도 409가 됩니다.
5. `USER_BOOK`을 만듭니다. 독서 상태와 날짜는 6.1, 6.4 규칙을 따릅니다.
6. `BOOK_REVIEW`를 만듭니다.
7. 커밋하고 201로 `UserBook`을 돌려줍니다.

어느 단계에서든 실패하면 전체가 롤백되어, 새로 만든 `BOOKS`도 남지 않습니다.

### 9.7 기존 설계 대비 변경점

| 대상 | 기존 | 변경 | 이유 |
| --- | --- | --- | --- |
| 도서 등록 | `BOOKS` 공유, 등록 방식 미정 | 회원이 검색 후 고르거나 직접 입력해서 생성 | 이번 정책 |
| `BOOKS` 수정·삭제 | `PATCH`로 제목·저자·카테고리 수정, 공유 중이면 409 `BOOK_SHARED` | 수정·삭제 없음. `BOOK_SHARED` 삭제 | 이번 정책 |
| `BOOKS.updated_at` | 있음 | 삭제 | 수정이 없어 의미 없음 |
| `BOOKS.isbn` | `varchar(20)`, 형식 검사 없음 | `varchar(13)`, ISBN-13으로 정규화 + 형식 `CHECK` | ISBN-10·13이 같은 책을 중복 등록하지 않게 함 |
| `BOOKS.category` | `varchar(100)` | 같은 타입 + 5개 값 `CHECK` | |
| AI 표지 위치 | `BOOK_REVIEW.ai_image_url`, `ai_image_status` | `USER_BOOK.cover_image_url`, `cover_image_status` | 확정 정책 |
| AI 실패 추적 | 없음 | 컬럼 없음. 생성 API(8장)는 DB를 쓰지 않고 실패는 그 응답으로만 알림 | 생성 중 DB 연결을 잡지 않음 |
| 리뷰 | 선택, 단독 삭제 API 있음 | 책 꽂을 때 필수, 단독 삭제 API 삭제 | 확정 정책 |
| `rating` | ERD `NOT NULL`, API는 선택 | `NOT NULL` + `CHECK 1~5`, API도 필수 | 기존 별점 표시·`sort=rating`에서 씀 (9.9) |
| 공개 범위 | 남의 서재는 403 | 서재 항목·독서 상태·리뷰 공개, 독서 기록은 본인만 | 서비스 정책 |
| 공개 조회 API | 없음 | `GET /members/{memberId}`, `GET /members/{memberId}/user-books`, `MEMBER_NOT_FOUND` | 다른 회원 프로필·서재 열람 |
| FK 삭제 규칙 | 없음 | `USER_BOOK` 하위·`MEMBER` → CASCADE, `BOOKS` → RESTRICT | 탈퇴·서재 삭제 시 연쇄 삭제 |
| 입력 규칙 | 제목 50자, 저자 200자, ISBN 20자 | 제목·저자 100자, ISBN 체크섬 | 이번 정책 |
| `POST /user-books` | 도서 필드가 최상위 | `bookId` 또는 `newBook` 중 하나 | 이번 정책 |
| `GET /books` | `keyword`, `isbn` | `title`, `author` 추가, ISBN 정규화, 정렬 규칙 | 중복 후보 검색 |
| API 개수 | 22개 | 22개 (24번까지 번호, 15·23번 삭제: 표지·기록 이미지는 기존 PATCH로 저장) | |
| ERD 사진 | 10장 이미지 | 9.1 mermaid로 대체 | 이미지는 옛 구조 |

기존 9장 검토 사항은 이렇게 처리했습니다.

- 반영: 1(수정 금지), 2(표지 위치), 3(category CHECK), 4(API 검사·DB 여유), 10(rating CHECK), 11(CASCADE)
- 반영 안 함: 5(Refresh Token 저장 — 테이블을 만들지 않음), 6(MEMBER 컬럼 추가), 7(`total_pages`), 8(AI 요청 시각·오류 컬럼)
- 9는 `USER_BOOK (member_id, book_id)` 인덱스로 처리하고, `member_id` 역정규화는 하지 않음

### 9.8 MVP에서 뺀 기능

- 공통 도서 수정·삭제 (회원·관리자 모두)
- 관리자가 도서를 미리 등록하는 기능, 관리자 기능 전체
- 도서 검수·승인 상태와 그 테이블
- 외부 도서 검색 API (나중에 자동 입력 보조로만 붙임. 없어도 등록 가능)
- 제목·저자가 같으면 같은 책으로 자동 판정하는 기능 (회원이 고름)
- 리뷰만 삭제하는 기능
- Refresh Token 서버 저장 (`REFRESH_TOKEN` 테이블)
- 도서 쪽수(`total_pages`)와 독서 진행률
- AI 이미지 요청 시각·오류 메시지 저장
- 회원 닉네임 (프로필은 가린 이메일로 표시)
- 제목·저자 검색용 `pg_trgm` 인덱스

### 9.9 결정 사항

| 항목 | 결정 | 이유 |
| --- | --- | --- |
| 삭제 확정 | `REFRESH_TOKEN`, `BOOKS.total_pages`, `BOOKS.updated_at`, `ai_image_requested_at`·`ai_image_error`(`USER_BOOK`, `BOOK_CALENDAR`) 삭제 | MVP 범위 밖이거나 동기 생성이라 저장할 필요가 낮음 |
| `USER_BOOK.started_at` | 유지 | 6.4 날짜 규칙, 7.1 상태 자동 전환, 7.3 캘린더 `periods`(읽은 기간)에서 씀. 기록 없이 `READING`이 된 경우 대신할 값이 없음 |
| `USER_BOOK.completed_at` | 유지 | 완독일·재독 규칙, 7.3 캘린더 `periods`(읽은 기간)에 씀. 대신할 값이 없음 |
| `BOOK_CALENDAR.reading_minutes` | 유지 | 6.3·7.3 독서 시간 통계에서 씀. 입력은 선택(기본 0) |
| `BOOK_REVIEW.rating` | 유지, 필수 | 기존 별점 표시·`sort=rating`에서 씀. `content` 필수도 그대로 |
| 시각 컬럼 | 모두 유지 | `BOOK_REVIEW`의 시각은 공개 리뷰의 작성·수정 시각이라 `USER_BOOK.updated_at`(독서 상태 변경에도 바뀜)으로 대신할 수 없음 |
| `readingStatus` 기본값 | `COMPLETED` 유지 | 기존 규칙과 지금 프론트 동작(리뷰 쓴 책 = 읽은 책)을 그대로 둠 |
| 프로필 표시 이름 | 이메일 앞부분을 가린 `displayName` | 컬럼을 늘리지 않고, 이메일을 공개하지 않음 |
| 남의 서재·리뷰 | 4.6·4.7 조회 전용 API로 공개 | 독서 기록·메모·기록 이미지는 계속 본인만 |

### 9.10 DBML

[dbdiagram.io](https://dbdiagram.io)에 그대로 붙여 넣을 수 있습니다. DBML에는 CHECK 문법이 없어 `note`로만 적었고, 실제 CHECK는 Flyway 마이그레이션에 넣습니다.

```dbml
Enum reading_status {
  WANT_TO_READ
  READING
  COMPLETED
}

Enum ai_image_status {
  NOT_GENERATED
  GENERATING
  COMPLETED
  FAILED
}

Table member {
  member_id bigint [pk, increment]
  email varchar(100) [not null, unique]
  password_hash varchar(255) [not null, note: 'BCrypt']
}

Table books {
  book_id bigint [pk, increment]
  isbn varchar(13) [unique, note: 'NULL 허용, ISBN-13 정규화. CHECK (isbn ~ ^97[89][0-9]{10}$)']
  title varchar(200) [not null]
  author varchar(200) [not null]
  category varchar(100) [not null, note: 'CHECK IN (소설, 에세이, IT, 과학, 기타)']
  created_at timestamp [not null]
  Note: '공통 도서. 최초 등록 후 수정·삭제 없음'
}

Table user_book {
  user_book_id bigint [pk, increment]
  member_id bigint [not null]
  book_id bigint [not null]
  reading_status reading_status [not null, default: 'WANT_TO_READ']
  started_at date
  completed_at date [note: 'CHECK (completed_at >= started_at)']
  cover_image_url text
  cover_image_status ai_image_status [not null, default: 'NOT_GENERATED']
  created_at timestamp [not null]
  updated_at timestamp [not null]

  indexes {
    (member_id, book_id) [unique]
  }
}

Table book_review {
  review_id bigint [pk, increment]
  user_book_id bigint [not null, unique]
  rating smallint [not null, note: 'CHECK (rating BETWEEN 1 AND 5)']
  content text [not null, note: '공백 제외 10~1,000자 (API 검사)']
  created_at timestamp [not null]
  updated_at timestamp [not null]
}

Table book_calendar {
  calendar_id bigint [pk, increment]
  user_book_id bigint [not null]
  reading_date date [not null]
  pages_read int [not null, note: 'CHECK (pages_read >= 1)']
  reading_minutes int [not null, default: 0, note: 'CHECK (reading_minutes BETWEEN 0 AND 1440)']
  memo text
  ai_image_url text
  ai_image_status ai_image_status [not null, default: 'NOT_GENERATED']
  created_at timestamp [not null]
  updated_at timestamp [not null]

  indexes {
    (user_book_id, reading_date)
  }
}

Ref: user_book.member_id > member.member_id [delete: cascade]
Ref: user_book.book_id > books.book_id [delete: restrict]
Ref: book_review.user_book_id - user_book.user_book_id [delete: cascade]
Ref: book_calendar.user_book_id > user_book.user_book_id [delete: cascade]
```
