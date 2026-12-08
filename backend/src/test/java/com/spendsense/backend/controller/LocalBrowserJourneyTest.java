package com.spendsense.backend.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.annotation.DirtiesContext;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.CategoryType;
import com.spendsense.backend.service.CurrentUserProvider;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

@EnabledIfEnvironmentVariable(named="RUN_BROWSER_JOURNEY",matches="true")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"server.address=127.0.0.1","spring.config.import=","spring.datasource.url=jdbc:h2:mem:browser;MODE=PostgreSQL;DB_CLOSE_DELAY=-1","spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=","spring.jpa.database-platform=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop","spring.flyway.enabled=false","app.data.allow-reset=true","app.ai.mode=disabled"})
@DirtiesContext
class LocalBrowserJourneyTest {
 @LocalServerPort int port;
 @Autowired UserAccountRepository users;@Autowired CategoryRepository categories;
 @MockitoBean CurrentUserProvider current;
 @Test void exercisesRealBrowserAndBackend()throws Exception{
  var owner=users.saveAndFlush(new UserAccount());when(current.getCurrentUser()).thenReturn(owner);categories.saveAndFlush(new Category(owner,"Food & Dining",CategoryType.EXPENSE));
  var process=new ProcessBuilder("npm","run","test:e2e","--","e2e/local-journey.spec.ts","--project=desktop");process.directory(Path.of("../frontend").toFile());var log=java.nio.file.Files.createTempFile("spendsense-real-browser-", ".log");process.redirectErrorStream(true);process.redirectOutput(log.toFile());
  var env=process.environment();env.put("VITE_BACKEND_URL","http://127.0.0.1:"+port);env.put("VITE_PORT","15173");env.put("PLAYWRIGHT_PORT","15173");env.put("PLAYWRIGHT_REAL_BACKEND","true");env.putIfAbsent("PLAYWRIGHT_CHANNEL","chrome");
  Process child=process.start();try{assertTrue(child.waitFor(90,TimeUnit.SECONDS),"Browser journey timed out");assertEquals(0,child.exitValue(),"Browser journey failed; output: "+java.nio.file.Files.readString(log));}finally{if(child.isAlive())child.destroyForcibly();}
 }
}
