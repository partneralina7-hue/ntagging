package com.ntagging.inquiry;

import com.ntagging.catalog.product.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/** 复用既有 inquiries 表的询盘持久化模型。 */
@Entity
@Table(name = "inquiries")
public class Inquiry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_number", nullable = false, unique = true, length = 64)
    private String publicNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, length = 255)
    private String company;

    @Column(nullable = false, length = 100)
    private String country;

    @Column(nullable = false, length = 320)
    private String email;

    @Column(length = 100)
    private String phone;

    @Column(length = 100)
    private String quantity;

    @Column(nullable = false, columnDefinition = "text")
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private InquiryStatus status;

    @Column(name = "internal_notes", columnDefinition = "text")
    private String internalNotes;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected Inquiry() {
        // 仅供 JPA 构造。
    }

    public Inquiry(
            String publicNumber, Product product, String name, String company, String country,
            String email, String phone, String quantity, String message) {
        this.publicNumber = publicNumber;
        this.product = product;
        this.name = name;
        this.company = company;
        this.country = country;
        this.email = email;
        this.phone = phone;
        this.quantity = quantity;
        this.message = message;
        this.status = InquiryStatus.NEW;
    }

    public void updateHandling(InquiryStatus status, String internalNotes) {
        this.status = status;
        this.internalNotes = internalNotes;
    }

    public Long getId() { return id; }
    public String getPublicNumber() { return publicNumber; }
    public Product getProduct() { return product; }
    public String getName() { return name; }
    public String getCompany() { return company; }
    public String getCountry() { return country; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getQuantity() { return quantity; }
    public String getMessage() { return message; }
    public InquiryStatus getStatus() { return status; }
    public String getInternalNotes() { return internalNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
