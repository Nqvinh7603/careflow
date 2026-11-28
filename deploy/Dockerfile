# Runtime image for the VPS: the jar is built beforehand (mvn package), so the server
# does not need Maven or the memory to run it.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY careflow.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
