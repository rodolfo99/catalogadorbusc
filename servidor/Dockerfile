FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B -ntp clean package
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /app/target/atlas.jar ./app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=70.0","-jar","app.jar"]
