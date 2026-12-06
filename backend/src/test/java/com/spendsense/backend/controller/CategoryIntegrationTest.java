package com.spendsense.backend.controller;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.CategoryType;
import com.spendsense.backend.repository.*;
import jakarta.persistence.EntityManager;
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:categories;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class CategoryIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserAccountRepository users;
    @Autowired CategoryRepository categories;
    @Autowired EntityManager em;
    @Test
    void listsOnlyActiveSystemAndCurrentOwnerCategories() throws Exception {
        UUID id=UUID.randomUUID();
        jdbc.update("insert into users (id,email,timezone,default_currency,created_at,updated_at) values (?,?,?,?,current_timestamp,current_timestamp)",
                id,"local@spendsense.invalid","Asia/Kolkata","INR");
        var owner=users.findById(id).orElseThrow();
        categories.saveAndFlush(new Category(null,"A system",CategoryType.EXPENSE));
        categories.saveAndFlush(new Category(owner,"B custom",CategoryType.INCOME));
        categories.saveAndFlush(new Category(users.saveAndFlush(new UserAccount()),"Private",CategoryType.EXPENSE));
        var archived=categories.saveAndFlush(new Category(null,"Archived",CategoryType.EXPENSE));
        jdbc.update("update categories set is_archived=true where id=?",archived.getId());
        em.clear();
        mvc.perform(get("/api/v1/categories")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].name").value("A system"))
            .andExpect(jsonPath("$[1].name").value("B custom"))
            .andExpect(jsonPath("$[1].type").value("INCOME"));
    }
}
