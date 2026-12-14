FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/*.jar app.jar
EXPOSE 8309
ENTRYPOINT ["java", "-jar", "app.jar"]
