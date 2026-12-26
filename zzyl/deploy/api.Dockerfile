FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN mkdir -p .local/logs && chown -R 10001:10001 .local
# 构建工作区可使用严格权限，运行用户只需读取应用包。
COPY --chown=0:10001 --chmod=0440 zzyl-admin.jar /app/zzyl-admin.jar
USER 10001:10001
RUN test -r /app/zzyl-admin.jar
EXPOSE 8081
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/zzyl-admin.jar"]
