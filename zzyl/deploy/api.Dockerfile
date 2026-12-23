FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN mkdir -p .local/logs && chown -R 10001:10001 .local
COPY zzyl-admin.jar /app/zzyl-admin.jar
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/zzyl-admin.jar"]
