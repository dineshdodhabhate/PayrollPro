FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src/ src/
RUN mvn --batch-mode package

FROM tomcat:10.1-jre17-temurin
COPY --from=build /src/target/payrollpro.war /usr/local/tomcat/webapps/ROOT.war
EXPOSE 8080
CMD ["catalina.sh", "run"]
