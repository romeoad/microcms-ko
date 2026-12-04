# Micro CMS

A simple content management system built with Spring Boot.

### Build and run

```bash
./mvnw clean package
STORE_FILE_PATH=<where your posts.json lives> UPLOADS_PATH=<directory for a lots of pictures> java -jar target/microcms-0.0.1-SNAPSHOT.jar
```

Uses file store for posts - point STORE_FILE_PATH environment variable to a file path to use a different file than the default `./posts.json`.

### start frontend application

```bash
cd frontend
pnpm install
pnpm dev
```

### AI-generated interviews

Set `OPENROUTER_API_KEY` in the **Spring Boot process environment** to enable
interview generation. An OpenRouter account and API key are required. The app
uses `openrouter/free` only; free model availability and rate limits vary.
Without a key, manual posting remains available.

On the New post page, enter a title and interviewee and select **Generate with
AI**. Only those two fields are sent to OpenRouter. The generated questions and
answers are explicitly marked as a fictional sample; review and replace them
with verified content. Generation also suggests a subtitle and tags and marks
the author as `AI-generated`; all fields remain editable. Generation never saves
a post automatically.

The generation endpoint is unauthenticated, like the rest of this app. Restrict
access when deploying publicly to protect the shared API key's quota.
