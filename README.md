# Purrview

![CI](https://github.com/nyangpun/purrview/actions/workflows/ci.yml/badge.svg)

Steam 게임에 평점과 리뷰를 남기고, 게임별 게시판에서 글을 쓸 수 있는 사이트입니다.
Spring Boot와 Thymeleaf로 만든 개인 프로젝트입니다.

## 주요 기능

- 회원
    - 이메일 회원가입과 인증 메일, 인증 메일 재발송
    - 로그인, 카카오·구글 로그인 (이메일을 받는 경우 인증된 이메일만 허용)
    - 마이페이지, 닉네임 수정
- 게임
    - SteamSpy API로 게임 목록과 태그 가져오기 (관리자)
    - 제목, 태그, 개발사, 유통사 검색
    - 최근 검색어 (Redis)
- 리뷰
    - 게임별 리뷰 목록과 페이징
    - 리뷰 작성, 수정(작성자), 삭제(작성자 또는 관리자)
- 게시판
    - 게임별 게시판 생성 (관리자)
    - 게시글 작성, 수정과 삭제(작성자 또는 관리자)

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어 | Java 21 |
| 프레임워크 | Spring Boot 3.5.9, Spring Security, Spring Data JPA |
| 화면 | Thymeleaf, Tailwind CSS |
| DB | H2 (로컬), PostgreSQL (prod 설정), Redis |
| 테스트·빌드 | JUnit 5, MockMvc, Gradle |
| 기타 | Docker, Docker Compose, GitHub Actions |

## ERD

테이블 사이는 JPA 연관관계 대신 id 값으로 참조합니다.

```mermaid
erDiagram
    MEMBER ||--o{ REVIEW : writes
    MEMBER ||--o{ POST : writes
    MEMBER ||--o{ EMAIL_VERIFICATION : has
    GAME ||--o{ REVIEW : has
    GAME ||--o| BOARD : has
    BOARD ||--o{ POST : contains

    MEMBER {
        long id
        string email
        string username
        string password
        string role
        boolean emailVerified
    }
    EMAIL_VERIFICATION {
        long id
        string token
        long memberId
        datetime expiresAt
    }
    GAME {
        long id
        long appid
        string name
        string developer
        string publisher
        string tag
    }
    REVIEW {
        long id
        string content
        int score
        long userId
        long gameId
    }
    BOARD {
        long id
        long gameId
        string title
    }
    POST {
        long id
        string title
        string content
        long boardId
        long userId
    }
```

## 로컬 실행

JDK 21이 필요합니다. 명령어는 PowerShell 기준입니다.

1. 설정 파일 만들기

```powershell
Copy-Item src/main/resources/application-secret.yml.default src/main/resources/application-secret.yml
```

`application-secret.yml`의 `NEED_TO_INPUT`에 메일 계정과 카카오·구글 OAuth 값을 넣습니다.
회원가입 메일과 소셜 로그인을 쓰지 않으면 그대로 두어도 됩니다.

2. Redis 실행 (최근 검색어용, 없어도 검색은 동작합니다)

```powershell
Copy-Item .env.example .env
docker compose up -d redis
```

3. 애플리케이션 실행

```powershell
.\gradlew.bat bootRun
```

`http://localhost:8080`으로 접속합니다.

### 테스트 계정

dev 프로필에서만 만들어지는 계정입니다.

| 이메일 | 비밀번호 |
|---|---|
| user1@test.com | 1234 |
| user2@test.com | 1234 |

### 관리자 계정

관리자를 만드는 화면은 없습니다. DB에서 role을 바꾼 뒤 다시 로그인합니다.

```sql
UPDATE member SET role = 'ADMIN' WHERE email = 'user1@test.com';
```

관리자로 로그인하면 상단 메뉴에서 게임 동기화와 태그 채우기를 실행할 수 있습니다.

## 테스트

```powershell
.\gradlew.bat build
```

`main` 브랜치에 push하거나 PR을 만들면 GitHub Actions에서 빌드와 테스트가 실행됩니다.

## 알려진 한계

[docs/known-limitations.md](docs/known-limitations.md)에 정리했습니다.