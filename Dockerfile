FROM eclipse-temurin:17-jdk-jammy AS jdk
FROM ghcr.io/cirruslabs/android-sdk:34
COPY --from=jdk /opt/java/openjdk /opt/java17
ENV JAVA_HOME=/opt/java17
ENV PATH=/opt/java17/bin:$PATH
WORKDIR /workspace
