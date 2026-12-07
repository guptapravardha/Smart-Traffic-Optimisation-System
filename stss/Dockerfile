# Smart Traffic Signal System - Render deployment (Java 17 + embedded Tomcat 10)
FROM eclipse-temurin:17-jdk
WORKDIR /app
COPY . /app
# Compile exactly as run.sh does (libraries are in lib/)
RUN mkdir -p out data && javac -nowarn -cp "lib/*" -d out src/traffic/*.java
# Render sets PORT; Main.java reads it and binds to 0.0.0.0
ENV JAVA_OPTS="-Xmx384m"
EXPOSE 10000
CMD ["sh", "-c", "exec java $JAVA_OPTS -cp 'out:lib/*' traffic.Main"]
