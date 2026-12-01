# ---------- Etape 1 : "builder image" -> compile le projet avec Maven + JDK 17 ----------
FROM maven:3.8.4-openjdk-17 AS builder
WORKDIR /app
COPY ./pom.xml .
# telecharge les dependances dans une couche separee (mise en cache tant que pom.xml ne change pas)
RUN mvn -B -q dependency:go-offline
COPY ./src ./src
# compile + execute les tests unitaires + produit target/*.jar
RUN mvn -B clean package

# ---------- Etape 2 : "runtime image" -> uniquement un JRE 17 + le jar ----------
FROM eclipse-temurin:17-jre-alpine
VOLUME /tmp
# le jar est copie DEPUIS l'etape builder (et non depuis la machine hote)
COPY --from=builder /app/target/*.jar /gateway-service.jar
ENTRYPOINT ["java","-jar","/gateway-service.jar"]
