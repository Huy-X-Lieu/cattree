package io.github.huyxlieu.cattree.demo;

import jakarta.annotation.Nullable;

public record DemoUser(
        String email,
        String password,
        String firstName,
        String lastName,
        @Nullable String phone,
        String role
        ) { }
