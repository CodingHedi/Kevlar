package com.example.rooms;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class MemberRepository {

    private final JdbcClient jdbc;

    MemberRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Member get(long id) {
        return jdbc.sql("SELECT id, email, company_id, company_admin FROM member WHERE id = :id")
                .param("id", id)
                .query(Member.class)
                .single();
    }
}
