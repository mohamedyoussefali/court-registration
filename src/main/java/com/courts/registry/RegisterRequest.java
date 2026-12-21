package com.courts.registry;

/** Body of POST /api/register. */
public final class RegisterRequest {
    public Long courtId;
    public String name;
    public String phone;
    public Boolean confirmDevice;
}
