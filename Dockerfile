# Build stage — Java 26 required by Kotlin 2.2.0
FROM maven:3.9-eclipse-temurin-24 AS build
WORKDIR /app
COPY pom.xml .
# Cache dependencies before copying source
RUN mvn dependency:go-offline -q
COPY src ./src
RUN mvn clean package -DskipTests -q

# Run stage — minimal JRE
FROM eclipse-temurin:24-jre
WORKDIR /app
COPY --from=build /app/target/newspaper-api-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]