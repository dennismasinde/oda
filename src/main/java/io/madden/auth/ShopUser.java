package io.madden.auth;

import java.io.Serializable;

/** The signed-in customer, stored in the HTTP session after Google sign-in. */
public record ShopUser(String googleSub, String email, String name, String picture) implements Serializable {
    public String displayName() {
        return name != null && !name.isBlank() ? name : email;
    }
}
