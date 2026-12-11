# API communiquant avec l'applciation IOT solar et controllant l'ESP32

## Création de la BDD
``` postgresql
> psql -U postgres
create role admin superuser login;
create role iotsolar login;
alter role iotsolar with password iotsolar
create role read_only login;
create role read_write login;
create database {iotsolar owner iotsolar;
\c iotsolar;
drop schema public;
create schema public authorization iotsolar;
exit
```

## Script pour supprimer la BDD
``` postgresql
drop table if exists esp_parameter cascade;
drop table if exists user_roles cascade;
drop table if exists users cascade;
drop table if exists roles cascade;
drop table if exists temperatures cascade;
drop table if exists reading_device cascade;
drop table if exists resistance_state cascade;
drop table if exists parameters cascade;

DROP SEQUENCE if exists esp_parameter_id_seq;
DROP SEQUENCE if exists parameters_id_seq;
DROP SEQUENCE if exists users_id_seq;
DROP SEQUENCE if exists temperatures_id_seq;
DROP SEQUENCE if exists reading_device_id_seq;
DROP SEQUENCE if exists resistance_state_id_seq;
DROP SEQUENCE if exists roles_id_seq;
DROP SEQUENCE if exists roles_id_seq;

delete from flyway_schema_history;
```

## Démarrer l'application pour la première fois
Un utilisateur `admin` est créé au premier démarrage avec le mot de passe de la variable d'environnement `ADMIN_INITIAL_PASSWORD` (obligatoire, sans contrainte de longueur).
Il est fortement conseillé de changer le mot de passe après la première connexion via la route `/users/me/password`.

Il faudra par la suite créer un nouvel utilisateur. Toutes les routes de l'API sont avec le rôle ROLE_USER.
Il faudra modifier le rôle de l'utilisateur créé pour qu'il puisse accéder à l'API via la route `/admin/users/{id}/promote`.

## Authentification

Le fonctionnement des jetons (accès + rafraîchissement) et le contrat pour l'application mobile sont décrits dans [docs/AUTH_CONTRACT.md](docs/AUTH_CONTRACT.md).

En résumé :
- jeton d'accès JWT de 15 minutes, à envoyer en `Authorization: Bearer <token>` ;
- jeton de rafraîchissement opaque de 30 jours, **à usage unique** : chaque `/auth/refresh` en donne un nouveau, et réutiliser un ancien jeton ferme la session ;
- session limitée à 90 jours depuis la connexion ;
- un jeton absent, expiré ou révoqué renvoie **401** ; un rôle insuffisant renvoie **403**.

### HTTPS et Cloudflare Tunnel

En production, l'API est exposée sur Internet par un **Cloudflare Tunnel** : Cloudflare gère le HTTPS, et `cloudflared` transmet les requêtes à l'API (HTTP, port 8080) depuis une adresse locale. Aucun port n'a besoin d'être ouvert sur la box : **ne pas rediriger le port 8080 sur Internet**.

- Le profil `prod` lit l'IP réelle du client dans l'en-tête `CF-Connecting-IP` (`server.tomcat.remoteip.remote-ip-header`). Tomcat ne fait confiance à cet en-tête que pour les requêtes venant d'une adresse privée (`cloudflared` sur le Raspberry ou dans Docker) : sans ça, tous les utilisateurs auraient l'IP de `cloudflared`, et la limitation des tentatives de connexion les bloquerait tous ensemble.
- En production, l'application mobile passe **uniquement** par l'adresse Cloudflare (`https://`). L'accès en `http://...:8080` (en clair) est réservé à l'environnement de développement local (profil `dev`).
- Le port 8080 n'a donc pas besoin d'être joignable depuis le réseau local en production. Recommandé dans `docker-compose.yml` : `"127.0.0.1:8080:8080"` si `cloudflared` tourne directement sur le Raspberry, ou supprimer `ports` et mettre `cloudflared` dans le réseau `app-network` s'il tourne dans Docker. Un appareil du réseau local ne peut alors ni lire le trafic, ni envoyer un faux `CF-Connecting-IP`.
- Optionnel : une règle de *rate limiting* Cloudflare (WAF) sur `/auth/login` ajoute une protection avant même d'atteindre le Raspberry.

## Mettre en place mqtt avec mosquitto et docker pour le local

### Certifcat pour SSL
Générer le fichier ca.key
``` bash
openssl genrsa -out ca.key 2048
```
Générer le fichier ca.crt à partir de la clé
``` bash
openssl req -new -x509 -days 365 -key ca.key -out ca.crt -subj "/C=FR/ST=Rhone/L=Lyon/O=MyOrg/CN=MyCA"
```
Générer la clé du serveur
``` bash
openssl genrsa -out server.key 2048
```
Dans subjectAltName il faut mettre l'IP ou DNS du serveur mosquitto et générer la demande de signature de certificat (CSR) pour le serveur :
``` bash
openssl req -new -out server.csr -key server.key -subj "/C=FR/ST=Rhone/L=Lyon/O=MyOrg/CN=localhost" -addext "subjectAltName=IP:192.168.1.100,DNS:mosquitto.local"
```
Dans mon cas ça n'a pas fonctionné (windows) il faut passer par un fichier d'extension :
Crée un fichier ext.cnf dans le même dossier que les certificats :
```
subjectAltName=IP:192.168.1.100,DNS:mosquitto.local
```
Et lancer la commande :
``` bash
openssl x509 -req -in server.csr -CA ca.crt -CAkey ca.key -CAcreateserial -out server.crt -days 365 -extfile ext.cnf
```
Signer le certificat du serveur avec la CA pour générer le certificat final du serveur :
``` bash
openssl x509 -req -in server.csr -CA ca.crt -CAkey ca.key -CAcreateserial -out server.crt -days 365
```
Déplacer tous les fichiers générés dans un dossier mosquitto/config

### Ajouter le certificat à java
Se mettre au niveau de mosquitto/config et exécuter la commande suivante pour ajouter le certificat à java :
``` bash
keytool -import -alias mosquittoCA -file ca.crt -keystore "C:\Program Files\Java\jdk-21\lib\security\cacerts" -storepass changeit
```
Pour lister tous les certificats existants dans java :
``` bash
keytool -list -keystore "C:\Program Files\Java\jdk-21\lib\security\cacerts" -storepass changeit
```
Pour supprimer un certificat précédent
``` bash
keytool -delete -alias mosquittoCA -keystore "C:\Program Files\Java\jdk-21\lib\security\cacerts" -storepass changeit
```

### Mosquitto.conf
```
listener 8883
cafile /mosquitto/config/ca.crt
certfile /mosquitto/config/server.crt
keyfile /mosquitto/config/server.key

require_certificate false
allow_anonymous false
password_file /mosquitto/config/passwordfile
```

### Lancer le docker
Attention : il faut créer le fichier passwordfile avant de lancer le docker sinon mosquitto ne démarrera pas, le laisser vierge, on rajoutera les utilisateurs après

``` bash
docker run --name mosquitto -it -p 8883:8883 -v \chemin\vers\mosquitto\config:/mosquitto/config eclipse-mosquitto
```

### Ajouter un utilisateur
``` bash
docker exec -it <container_id> mosquitto_passwd -b /mosquitto/config/passwordfile <user> <password>
```
## Déploiement en container
Il faut ajouter le fichier ca.crt dans le dossier certs qui est à la racine du projet pour que l'application puisse communiquer avec mosquitto en SSL
```
solar-iot/
├── certs/
|   └── ca.crt
├── src/
│   └── ...
├── docker-compose.yml
├── Dockerfile
├── .env
└── entrypoint.sh
```
Créer le fichier .env à la racine du projet avec les variables d'environnement nécessaires à l'application
```
DB_HOST=
DB_PORT=
DB_NAME=
DB_USER=
DB_PASSWORD=

MQTT_HOST=
MQTT_PORT=
MQTT_USER=
MQTT_PASSWORD=

# Clé de signature des jetons, au moins 256 bits en base64 : openssl rand -base64 64
JWT_SECRET=

# Mot de passe du compte admin, utilisé seulement au premier démarrage
ADMIN_INITIAL_PASSWORD=
```

Changer `JWT_SECRET` invalide tous les jetons d'accès en cours (les utilisateurs se reconnectent automatiquement avec leur jeton de rafraîchissement).
Le fichier entrypoint.sh est utilisé pour ajouter le ca.crt dans le keystore de java au démarrage du container pour que l'application puisse communiquer avec mosquitto en SSL


Lancer la commande suivante pour builder l'image et la lancer en local
``` bash
docker compose up -d
```

## Mettre l'application en prod sur un raspberry pi
### La première fois

Se connecter au repo github (stockage de l'image)
``` bash
echo "VOTRE_TOKEN" | docker login ghcr.io -u VOTRE_USERNAME --password-stdin
```
Builder et push l'image sur le repo. Attention le username doit être en minuscule
``` bash
docker buildx build --platform linux/arm64 -t ghcr.io/VOTRE_USERNAME/iot-solar-api:latest --push .
```
Si c'est la première fois que buildx est utilisé il faut lancer la commande suivante
``` bash
docker buildx create --use
```
Transférer les fichiers de config sur le raspberry pi
``` bash
scp docker-compose.yml pi@<IP_RASPBERRY>:/home/pi/iot-solar/
scp .env pi@<IP_RASPBERRY>:/home/pi/iot-solar/
# si besoin de transférer les certificats pour mqtt (pour ma part il se trouve déjà sur le raspberry pi)
scp -r certs/ pi@<IP_RASPBERRY>:/home/pi/iot-solar/certs/
```
Se connecter au raspberry pi et s'authentifier sur le repo github pour pouvoir pull l'image. Attention le username doit être en minuscule
``` bash
ssh pi@<IP_RASPBERRY>
echo "VOTRE_TOKEN" | docker login ghcr.io -u VOTRE_USERNAME --password-stdin
```
Lancer l'application
``` bash
cd iot-solar
docker-compose up -d
```
### Mettre à jour sur le raspberry pi
⚠️Attention en cas de modification du docker-compose.yml ou du .env il faut les transférer à nouveau sur le raspberry pi avant de pull la nouvelle image

Mettre à jour l'image sur le repo github
``` bash
docker buildx build --platform linux/arm64 -t ghcr.io/VOTRE_USERNAME/iot-solar-api:latest --push .
```
Sur le raspberry pi, pull la nouvelle image (se connecter au repo si nécessaire)
``` bash
docker compose pull
docker compose up -d
```

## Températures en temps réel (SSE)

Les utilisateurs authentifiés (rôles `ADMIN` ou `USER`) peuvent ouvrir `GET /temperatures/stream` avec l'en-tête `Accept: text/event-stream` et leur en-tête `Authorization` habituel.

- À la connexion, un premier événement `last-temperatures` contient les dernières températures de chaque sonde : inutile d'appeler l'endpoint des dernières températures avant.
- Ensuite, un événement `last-temperatures` est envoyé après chaque enregistrement de température (une fois la transaction validée). L'application peut alors rafraîchir l'endpoint d'évolution.
- Un commentaire SSE `heartbeat` est envoyé toutes les 15 secondes pour garder la connexion ouverte.
- La connexion est fermée par le serveur au bout de 10 minutes, ou plus tôt à l'expiration du jeton d'accès : le client doit se reconnecter (en rafraîchissant son jeton s'il reçoit 401). Les événements ne sont pas rejoués, mais l'événement initial redonne l'état courant.

⚠️ L'API `EventSource` des navigateurs ne permet pas d'envoyer l'en-tête `Authorization` : utiliser un client SSE qui le permet (par exemple OkHttp-sse sur Android).
