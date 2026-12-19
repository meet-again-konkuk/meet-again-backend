dependencies {
    testImplementation("com.tngtech.archunit:archunit:1.3.0")
}

val inspectedModules = rootProject.subprojects.filter { it != project && it.subprojects.isEmpty() }

tasks.withType<Test>().configureEach {
    inspectedModules.forEach { module ->
        dependsOn("${module.path}:classes")
    }
    val modules = inspectedModules.joinToString("|") { module ->
        val classesDirs = module.extensions.getByType<SourceSetContainer>()["main"].output.classesDirs.files
        "${module.path}=${classesDirs.joinToString(";") { it.absolutePath }}"
    }
    systemProperty("architecture.modules", modules)
    providers.gradleProperty("archunit.allowStoreCreation").orNull?.let {
        systemProperty("archunit.freeze.store.default.allowStoreCreation", it)
    }
    inputs.files(inspectedModules.map { module -> module.extensions.getByType<SourceSetContainer>()["main"].output.classesDirs })
        .withPropertyName("inspectedClasses")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
