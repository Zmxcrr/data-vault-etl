plugins {
    java
    application
}

group = "com.datavault"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.postgresql:postgresql:42.7.3")

    implementation("com.zaxxer:HikariCP:5.1.0")

    implementation("org.slf4j:slf4j-api:2.0.12")
    implementation("ch.qos.logback:logback-classic:1.5.13")

    implementation("com.typesafe:config:1.4.3")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass.set("com.datavault.etl.DataVaultETL")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<JavaExec>("runETL") {
    group = "application"
    description = "Run Data Vault ETL process"
    mainClass.set("com.datavault.etl.DataVaultETL")
    classpath = sourceSets["main"].runtimeClasspath
}

tasks.register<JavaExec>("runETLWithMatching") {
    group = "application"
    description = "Run Data Vault ETL process with category matching"
    mainClass.set("com.datavault.etl.DataVaultETL")
    classpath = sourceSets["main"].runtimeClasspath
    args("--with-matching")
}