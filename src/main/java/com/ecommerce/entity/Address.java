package com.ecommerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "addresses")
public class Address extends SoftDeleteEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    public User user;

    @Column(name = "label", nullable = false, length = 30)
    public String label = "Home";

    @Column(name = "full_name", nullable = false, length = 120)
    public String fullName;

    @Column(name = "phone", nullable = false, length = 20)
    public String phone;

    @Column(name = "line1", nullable = false, length = 200)
    public String line1;

    @Column(name = "line2", length = 200)
    public String line2;

    @Column(name = "city", nullable = false, length = 80)
    public String city;

    @Column(name = "state", nullable = false, length = 80)
    public String state;

    @Column(name = "postal_code", nullable = false, length = 10)
    public String postalCode;

    @Column(name = "country", nullable = false, length = 60)
    public String country = "India";

    @Column(name = "is_default", nullable = false)
    public boolean isDefault;
}
