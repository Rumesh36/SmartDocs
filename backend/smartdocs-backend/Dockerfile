# ================================
# Stage 1: Build Spring Boot app
# ================================
FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /app

COPY pom.xml .
COPY src ./src

RUN mvn -B clean package

# ================================
# Stage 2: Runtime image
# ================================
FROM eclipse-temurin:17-jre

WORKDIR /app

# Install Tesseract OCR and English language data
RUN apt-get update \
    && apt-get install -y --no-install-recommends \
       tesseract-ocr \
       tesseract-ocr-eng \
       ca-certificates \
    && rm -rf /var/lib/apt/lists/*

# Copy executable Spring Boot JAR
COPY --from=build /app/target/*.jar app.jar

# Application configuration
ENV PORT=8080
ENV OCR_PROVIDER=tesseract
ENV TESSERACT_PATH=/usr/bin/tesseract
ENV TESSERACT_LANG=eng

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "java ${JAVA_OPTS:-} -jar app.jar"]
