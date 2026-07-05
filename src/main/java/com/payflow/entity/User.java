package com.payflow.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.proxy.HibernateProxy;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false, unique = true)
    private String email;

    private String phone;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status;

    // Already BCrypt-hashed by the time it reaches this entity — hashing is a
    // service-layer concern (see UserService.register), the same separation
    // already used for every other business rule in this codebase.
    @Column(nullable = false)
    private String password;

    // Not settable from the constructor's caller-supplied arguments: every
    // self-registered account is USER. Promoting to ADMIN is a deliberate,
    // out-of-band action (e.g. a direct DB update), not something a
    // registration payload should ever be able to request for itself.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    protected User() {
        // required by JPA
    }

    public User(String fullName, String email, String phone, String password) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.password = password;
        this.status = UserStatus.PENDING;
        this.role = Role.USER;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public void verify() {
        this.status = UserStatus.VERIFIED;
    }

    public void block() {
        this.status = UserStatus.BLOCKED;
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UserStatus getStatus() {
        return status;
    }

    public String getPassword() {
        return password;
    }

    public Role getRole() {
        return role;
    }

    // Equals/hashCode use only the id, and hashCode is constant. An all-fields
    // (IDE-generated) implementation breaks the Set contract: a managed entity's
    // hashCode would change as fields are updated after being placed in a HashSet.
    // getClass() is compared through the Hibernate-proxy-aware helper below because
    // a lazy-loaded proxy's getClass() returns a generated subclass, not User.class —
    // a plain "this.getClass() != o.getClass()" check would wrongly report a proxy
    // and its real entity as unequal.
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null) {
            return false;
        }
        Class<?> thisClass = effectiveClass(this);
        Class<?> otherClass = effectiveClass(o);
        if (!thisClass.equals(otherClass)) {
            return false;
        }
        User other = (User) o;
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    private static Class<?> effectiveClass(Object o) {
        return o instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : o.getClass();
    }
}
