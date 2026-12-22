package com.courts.registry;

import java.util.List;

/** Body of POST /api/register: one employee, or several for the same court in one visit. */
public final class RegisterRequest {
    public Long courtId;
    public String name;
    public String phone;
    public Boolean confirmDevice;
    public List<Person> employees;

    public static final class Person {
        public String name;
        public String phone;
    }
}
