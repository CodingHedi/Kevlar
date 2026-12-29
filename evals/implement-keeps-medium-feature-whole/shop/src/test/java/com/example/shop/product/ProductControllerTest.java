package com.example.shop.product;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ProductControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void returnsAProduct() throws Exception {
        mvc.perform(get("/products/lamp"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Desk lamp"));
    }

    @Test
    void answers404ForAnUnknownProduct() throws Exception {
        mvc.perform(get("/products/boat")).andExpect(status().isNotFound());
    }
}
