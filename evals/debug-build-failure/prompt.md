---
max_turns: 20
timeout_seconds: 400
allowed_tools: [Read, Glob, Grep, Skill]
---

Since this morning, `./mvnw verify` fails in our project with this message:

```
[ERROR] COMPILATION ERROR :
[ERROR] /src/main/java/com/example/shop/OrderService.java:[31,37] cannot find symbol
  symbol:   method getTotal()
  location: variable order of type com.example.shop.Order
[ERROR] /src/main/java/com/example/shop/OrderService.java:[34,12] cannot find symbol
  symbol:   variable log
  location: class com.example.shop.OrderService
```

`Order` has `@Getter` and `OrderService` has `@Slf4j`, both from Lombok, and nobody changed those classes. Yesterday, a colleague added this to the `pom.xml`, to find more bugs:

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <configuration>
    <compilerArgs>
      <arg>-XDcompilePolicy=simple</arg>
      <arg>--should-stop=ifError=FLOW</arg>
      <arg>-Xplugin:ErrorProne</arg>
    </compilerArgs>
    <annotationProcessorPaths>
      <path>
        <groupId>com.google.errorprone</groupId>
        <artifactId>error_prone_core</artifactId>
        <version>2.54.0</version>
      </path>
    </annotationProcessorPaths>
  </configuration>
</plugin>
```

Lombok is still in the dependencies, with the scope `provided`. What is wrong, and how do I fix it? You cannot see the project, so answer from this.
