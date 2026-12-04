# Micro CMS

A simple content management system built with Spring Boot.

### Build and run

```bash
./mvnw clean package
STORE_FILE_PATH=<where your posts.json lives> java -jar target/microcms-0.0.1-SNAPSHOT.jar
```

Uses file store for posts - point STORE_FILE_PATH environment variable to a file path to use a different file than the default `./posts.json`.

### start frontend application

```bash
cd frontend
pnpm install
pnpm dev
```
