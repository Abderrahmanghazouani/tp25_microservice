# TP 25 : Conteneurisation des microservices avec Docker et découverte de services via Consul

Module **Architecture Microservices : conception, déploiement et orchestration**.

## 1. Objectifs

- Expliquer pourquoi Docker est utile pour des microservices.
- Écrire un **Dockerfile multi-stage** pour un microservice Spring Boot.
- Orchestrer 6 conteneurs avec **Docker Compose** : MySQL, Consul, Gateway, Client, Voiture et phpMyAdmin.
- Comprendre la différence entre **`localhost`** (le conteneur lui-même) et les **noms DNS Docker** (`mysql`, `consul`, `gateway-service`).
- Vérifier l'**enregistrement automatique** des services dans Consul.
- Diagnostiquer les problèmes classiques : ports, réseau, base de données, dépendances.

## 2. Architecture

```
                         réseau Docker bridge « microservices-network »
 ┌──────────────────────────────────────────────────────────────────────────────────────┐
 │  consul-container :8500  ◄── enregistrement + health checks (/actuator/health) ──┐     │
 │        ▲  catalogue                                                              │     │
 │        │                                                                         │     │
 │  gateway-service :8888 ── lb://SERVICE-CLIENT ──► client-service :8088 ──► mysql:3306/Micro_ClientDB
 │        ▲               └─ lb://SERVICE-VOITURE ─► voiture-service :8089 ─► mysql:3306/Micro_VoitureDB
 │        └──────────── http://gateway-service:8888/SERVICE-CLIENT ───┘ (enrichissement voiture → client)
 │  phpmyadmin :80 ──► mysql:3306                                                         │
 └──────────────────────────────────────────────────────────────────────────────────────┘
   Ports publiés sur le PC : 8500 (Consul UI), 8888 (Gateway), 8088 (Client), 8089 (Voiture), 3306 (MySQL), 8081 (phpMyAdmin)
```

| Conteneur | Image | Port | Nom dans Consul |
|---|---|---|---|
| `mysql-container1` | `mysql:8.0` | 3306 | — |
| `consul-container` | `hashicorp/consul:1.15.4` | 8500 | `consul` |
| `gateway-service` | `gateway-service:1.0` (Dockerfile) | 8888 | `SERVICE-GATEWAY` |
| `client-service` | `client-service:1.0` (Dockerfile) | 8088 | `SERVICE-CLIENT` |
| `voiture-service` | `voiture-service:1.0` (Dockerfile) | 8089 | `SERVICE-VOITURE` |
| `phpmyadmin` | `phpmyadmin/phpmyadmin` | 8081 → 80 | — |

Les microservices viennent du TP23 (version migrée vers Consul). Ils sont renommés `clientService`, `voitureService` et `gatewayService`.

## 3. Structure

```
tp25/
├── docker-compose.yml
├── pom.xml                       (agrégateur, pour IntelliJ et « mvn test »)
├── clientService/   Dockerfile  .dockerignore  pom.xml  src/   (API /api/client, base Micro_ClientDB)
├── voitureService/  Dockerfile  .dockerignore  pom.xml  src/   (API /api/car, base Micro_VoitureDB)
├── gatewayService/  Dockerfile  .dockerignore  pom.xml  src/   (Spring Cloud Gateway + discovery locator)
└── screenshots/
```

## 4. Étapes réalisées

### Étape 1 : pourquoi Docker pour des microservices

Sans Docker, il faut gérer plusieurs projets, plusieurs dépendances (base, découverte, gateway), plusieurs ports et plusieurs configurations. Docker apporte trois choses :

- **l'isolation** : chaque service a son propre environnement ;
- **la reproductibilité** : même image, même résultat sur toutes les machines ;
- **le démarrage global** : un seul fichier Compose suffit.

> « Docker permet de lancer toute l'architecture microservices de manière reproductible, sans installation manuelle service par service. »

### Étapes 2 et 3 : Dockerfile multi-stage (Client, puis Voiture et Gateway)

```dockerfile
# ---------- Etape 1 : "builder image" -> compile le projet avec Maven + JDK 17 ----------
FROM maven:3.8.4-openjdk-17 AS builder
WORKDIR /app
COPY ./pom.xml .
RUN mvn -B -q dependency:go-offline     # couche des dépendances, mise en cache
COPY ./src ./src
RUN mvn -B clean package                # compile + exécute les tests unitaires + produit target/*.jar

# ---------- Etape 2 : "runtime image" -> uniquement un JRE 17 + le jar ----------
FROM eclipse-temurin:17-jre-alpine
VOLUME /tmp
COPY --from=builder /app/target/*.jar /client-service.jar
ENTRYPOINT ["java","-jar","/client-service.jar"]
```

La **builder image** compile le projet et contient Maven et le JDK, soit plusieurs centaines de Mo. La **runtime image** se contente d'exécuter le jar, avec un JRE léger.

On copie le même Dockerfile dans `voitureService/` et `gatewayService/`. Seul le nom du jar change : `voiture-service.jar` et `gateway-service.jar`.

**Corrections par rapport au Dockerfile de l'énoncé :**

| Énoncé | Problème | Version utilisée |
|---|---|---|
| `ARG JAR_FILE=target/*.jar` + `COPY ${JAR_FILE} ...` | Le jar est copié depuis le **contexte hôte** et non depuis l'étape `builder`. Le build échoue si le projet n'a pas été compilé sur le PC avant. | `COPY --from=builder /app/target/*.jar ...` |
| `FROM openjdk:17-jdk-alpine` | Image dépréciée et non publiée pour Java 17 en Alpine | `eclipse-temurin:17-jre-alpine` (JRE seul, plus léger) |
| `COPY ./src` avant `COPY ./pom.xml` | Les dépendances sont retéléchargées à chaque modification du code | `pom.xml` copié d'abord, puis `dependency:go-offline` |

### Étape 4 : test rapide d'une image

```bash
docker build -t client-service:1.0 ./clientService
```

### Étape 5 : docker-compose.yml

Voici les extraits importants (fichier complet : [`docker-compose.yml`](docker-compose.yml)) :

```yaml
  client-service:
    build: { context: ./clientService }
    ports: ["8088:8088"]
    depends_on:
      mysql: { condition: service_healthy }   # attend que MySQL réponde
      consul: { condition: service_started }
      gateway-service: { condition: service_started }
    restart: on-failure
    environment:
      SPRING_CLOUD_CONSUL_HOST: consul        # nom DNS Docker, pas localhost
      SPRING_CLOUD_CONSUL_PORT: 8500
      SPRING_CLOUD_CONSUL_DISCOVERY_ENABLED: 'true'
      SPRING_DATASOURCE_URL: jdbc:mysql://mysql:3306/Micro_ClientDB?createDatabaseIfNotExist=true&allowPublicKeyRetrieval=true&useSSL=false
      SPRING_DATASOURCE_USERNAME: root
      SPRING_DATASOURCE_PASSWORD: root

  voiture-service:
    ...
    environment:
      SPRING_DATASOURCE_URL: jdbc:mysql://mysql:3306/Micro_VoitureDB?...
      CLIENT_SERVICE_URL: http://gateway-service:8888/SERVICE-CLIENT   # appel inter-services
```

**Pourquoi `mysql` et pas `localhost` ?** Dans un conteneur, `localhost` désigne **le conteneur lui-même**. Docker Compose crée un réseau où chaque **nom de service est un nom DNS** :

- `jdbc:mysql://mysql:3306/...` est correct ;
- `jdbc:mysql://localhost:3306/...` échoue (connexion refusée).

Le même problème existait dans le code du service voiture, qui appelait `http://localhost:8888/SERVICE-CLIENT` en dur. L'URL est désormais une propriété :

```java
@Value("${client-service.url:http://localhost:8888/SERVICE-CLIENT}")
private String URL;
```

```yaml
# application.yml
client-service:
  url: ${CLIENT_SERVICE_URL:http://localhost:8888/SERVICE-CLIENT}
```

Ainsi, `localhost` reste la valeur par défaut en local, et Docker la remplace par `gateway-service`.

**Autres ajustements par rapport à l'énoncé :**

| Énoncé | Problème | Version utilisée |
|---|---|---|
| `consul:1.15.4` | L'image officielle `consul` est dépréciée par HashiCorp | `hashicorp/consul:1.15.4` + `agent -dev -client=0.0.0.0 -ui` |
| `mysql:latest` | Version non figée, différente à chaque pull | `mysql:8.0` + `healthcheck` (`mysqladmin ping`) |
| `depends_on: [mysql]` | N'attend que le **démarrage** du conteneur, pas que MySQL soit prêt. Résultat : `Communications link failure` | `condition: service_healthy` + `restart: on-failure` |
| — | MySQL 8 avec un client non SSL : `Public Key Retrieval is not allowed` | `allowPublicKeyRetrieval=true&useSSL=false` |

Chaque service s'enregistre dans Consul avec `prefer-ip-address: true`. Consul, qui est dans le même réseau, vérifie toutes les 10 s l'URL `http://<IP du conteneur>:<port>/actuator/health`.

### Étape 6 : lancement

```bash
docker compose up -d --build
docker compose ps
docker compose logs -f client-service
```

![docker compose up / ps](screenshots/01-docker-compose-up-ps.png)

Les 6 conteneurs sont **Up**, et MySQL est **healthy**. Client et Voiture ont démarré une fois MySQL prêt, grâce à la condition `service_healthy`.

## 5. Vérifications (résultats obtenus)

### Vérification 1 : Consul UI (http://localhost:8500)

Les 3 microservices sont enregistrés automatiquement et en bonne santé : **SERVICE-CLIENT, SERVICE-GATEWAY et SERVICE-VOITURE** sont ✅ *passing*.

![Services Consul](screenshots/02-consul-services.jpg)

Le détail d'une instance montre l'adresse **IP du conteneur dans le réseau Docker** (`172.19.0.6:8089`) et les checks *passing* :

![Instance SERVICE-VOITURE](screenshots/03-consul-service-voiture.jpg)

Résultat de `GET /v1/health/state/any` :

```
SERVICE-CLIENT : passing  HTTP GET http://172.19.0.7:8088/actuator/health: 200 {"status":"UP"}
SERVICE-GATEWAY: passing  HTTP GET http://172.19.0.5:8888/actuator/health: 200 {"status":"UP"}
SERVICE-VOITURE: passing  HTTP GET http://172.19.0.6:8089/actuator/health: 200 {"status":"UP"}
```

### Vérification 2 : communication via la Gateway (découverte par Consul)

![Tests via la Gateway](screenshots/04-tests-gateway.jpg)

| Requête | Résultat |
|---|---|
| `GET http://localhost:8888/SERVICE-CLIENT/api/client` | 200 : 3 clients (Amine SAFI, Amal ALAOUI, Samir RAMI) |
| `GET http://localhost:8888/SERVICE-CLIENT/api/client/2` | 200 : `{"id":2,"nom":"Amal ALAOUI","age":22.0}` |
| `GET http://localhost:8888/SERVICE-VOITURE/api/car` | 200 : 3 voitures **enrichies avec leur client** |
| `GET http://localhost:8888/SERVICE-VOITURE/api/car/1` | 200 : Toyota Yaris + client Amine SAFI |

Le chemin d'une requête `GET /SERVICE-VOITURE/api/car` est le suivant :

1. La Gateway résout `lb://SERVICE-VOITURE` dans le catalogue Consul et envoie la requête à `voiture-service`.
2. `voiture-service` appelle `http://gateway-service:8888/SERVICE-CLIENT/api/client`, par le nom DNS Docker.
3. La Gateway résout `SERVICE-CLIENT` dans Consul et transmet à `client-service`.
4. `client-service` lit la base `Micro_ClientDB`.

**Aucune adresse IP n'est écrite en dur.**

Les 3 voitures de test ont été ajoutées avec Spring Data REST (`POST http://localhost:8089/cars`). Les ports directs répondent aussi : `http://localhost:8088/api/client` et `http://localhost:8089/api/car`.

### Vérification 3 : phpMyAdmin (http://localhost:8081)

Connexion : serveur `mysql`, utilisateur `root`, mot de passe `root`. On y voit les bases **Micro_ClientDB** et **Micro_VoitureDB**, créées automatiquement grâce à `createDatabaseIfNotExist=true` et à `ddl-auto=update`.

![phpMyAdmin](screenshots/05-phpmyadmin.jpg)

### Tests unitaires (exécutés aussi pendant `docker build`)

**13 tests JUnit 5 / Mockito / MockMvc**, sans base ni Consul :

| Classe | Tests |
|---|---|
| `ClientServiceTest` | `findAll`, `findById` (existant / inexistant → exception), `addClient` |
| `ClientControllerTest` | `GET /api/client`, `GET /api/client/{id}`, `POST /api/client` (JSON) |
| `CarServiceTest` | enrichissement voiture + client, client introuvable → `null`, `findById` appelle **`http://gateway-service:8888/SERVICE-CLIENT`**, voiture inexistante → exception |
| `CarControllerTest` | `GET /api/car`, `GET /api/car/{id}` |

![Tests unitaires](screenshots/06-tests-unitaires.png)

Les tests `*ApplicationTests.contextLoads` sont marqués `@Disabled`. Ils chargent tout le contexte Spring, donc ils ont besoin de MySQL et de Consul, et feraient échouer `mvn package` dans le Dockerfile.

## 6. Mini défis

```bash
# Défi 1 : redémarrer un service et observer Consul
docker compose restart client-service
#   -> dans Consul, SERVICE-CLIENT disparaît (désinscription à l'arrêt) puis réapparaît (passing) ~20-30 s plus tard

# Défi 2 : lire les logs de la Gateway
docker compose logs -f gateway-service
#   -> "Started GatewayApplication", connexion à consul:8500, "Registering service with consul: NewService{id='SERVICE-GATEWAY-8888'...}"
```

## 7. Problèmes classiques et diagnostic

| Symptôme | Cause | Solution |
|---|---|---|
| `port is already allocated` | Port déjà pris sur le PC : MySQL XAMPP (3306), Consul du TP23 (8500), phpMyAdmin du TP24 (8081) | Arrêter les autres stacks (`docker compose down`) ou XAMPP, ou changer le port côté hôte |
| `Communications link failure` au démarrage | Service démarré avant que MySQL soit prêt | `healthcheck` + `depends_on: condition: service_healthy` + `restart: on-failure` |
| Service absent de Consul | `SPRING_CLOUD_CONSUL_HOST` absent, donc le service cherche `localhost:8500` | Variable `SPRING_CLOUD_CONSUL_HOST: consul` |
| Service **critical** (rouge) dans Consul | Actuator manquant, ou adresse non joignable | Dépendance `spring-boot-starter-actuator` + `prefer-ip-address: true` |
| `/SERVICE-VOITURE/api/car` → 500 | Le service voiture appelle `localhost:8888` | `CLIENT_SERVICE_URL=http://gateway-service:8888/SERVICE-CLIENT` |
| `Cannot find pom.xml` au build | Mauvais `context` dans le compose | `context: ./clientService` |

## 8. Lancer le projet

```bash
git clone https://github.com/Abderrahmanghazouani/tp25_microservice.git
cd tp25_microservice
docker compose up -d --build        # ~5-10 min au premier build (téléchargement des dépendances Maven)
# Consul : http://localhost:8500   Gateway : http://localhost:8888/SERVICE-CLIENT/api/client
docker compose down                 # arrêter
mvn test                            # tests unitaires (depuis la racine)
```

## 9. Résumé de révision pour le QCM

- **Docker et microservices** : isolation, reproductibilité, un seul `docker compose up` pour toute l'architecture.
- **Dockerfile multi-stage** :
  - `FROM maven:... AS builder` compile le code ;
  - `FROM <jre>` exécute le jar ;
  - `COPY --from=builder` récupère le jar de la première étape ;
  - l'image finale est petite, sans Maven ni code source.
- **Instructions** :
  - `FROM`, `WORKDIR`, `COPY`, `RUN` (au build), `ENTRYPOINT` / `CMD` (au démarrage) ;
  - `EXPOSE` ne fait que documenter le port ;
  - `VOLUME /tmp` sert au répertoire temporaire de Tomcat.
- **Cache des couches** : copier `pom.xml` avant `src/` pour garder les dépendances en cache.
- **docker build** : `docker build -t nom:tag <contexte>`. Le contexte est le dossier envoyé au démon Docker ; `.dockerignore` en exclut des fichiers.
- **Docker Compose** :
  - clés : `services`, `build.context`, `image`, `ports "hôte:conteneur"`, `environment`, `depends_on`, `networks`, `healthcheck`, `restart` ;
  - commandes : `up -d --build`, `ps`, `logs -f <svc>`, `restart <svc>`, `down`.
- **Réseau** : Compose crée un réseau bridge où **le nom du service est un nom DNS**. `localhost` dans un conteneur désigne le conteneur lui-même.
- **`depends_on`** gère seulement l'**ordre de démarrage**. Pour attendre qu'un service soit **prêt**, il faut `healthcheck` + `condition: service_healthy`.
- **Spring Boot et variables d'environnement** : `SPRING_DATASOURCE_URL` et `SPRING_CLOUD_CONSUL_HOST` remplacent les valeurs de `application.yml` (*relaxed binding*). La même image fonctionne donc en local et en Docker.
- **Consul en Docker** :
  - image `hashicorp/consul`, mode `agent -dev`, UI sur le port **8500**, DNS sur le port 8600 ;
  - les services s'enregistrent avec `spring-cloud-starter-consul-discovery` ;
  - health check HTTP sur `/actuator/health` ; `prefer-ip-address` déclare l'IP du conteneur.
- **Gateway** : `spring.cloud.gateway.discovery.locator.enabled=true` crée une route `/NOM-SERVICE/**` vers `lb://NOM-SERVICE` pour chaque service du catalogue Consul.
- **Ports du TP** : Consul 8500, MySQL 3306, phpMyAdmin 8081, Gateway 8888, Client 8088, Voiture 8089.
