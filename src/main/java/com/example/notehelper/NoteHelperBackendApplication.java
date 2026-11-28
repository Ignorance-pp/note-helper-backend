package com.example.notehelper;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.example.notehelper.mapper")
public class NoteHelperBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(NoteHelperBackendApplication.class, args);
    }

}
