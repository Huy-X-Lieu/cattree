# Stage 1: split the jar into layers that change at different speeds
FROM eclipse-temurin:25-jre AS layers
WORKDIR /build
COPY target/cattree-*.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --layers --destination extracted

# Stage 2: what runs
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 10001 cattree && mkdir -p /data/posters && chown -R cattree /data
WORKDIR /app
COPY --from=layers /build/extracted/dependencies/ ./
COPY --from=layers /build/extracted/spring-boot-loader/ ./
COPY --from=layers /build/extracted/snapshot-dependencies/ ./
COPY --from=layers /build/extracted/application/ ./
USER cattree
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
