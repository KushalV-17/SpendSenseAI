package com.spendsense.backend.entity;

import com.spendsense.backend.enums.TransactionType;
import jakarta.persistence.*;

@Entity
@Table(name="merchant_rules",uniqueConstraints=@UniqueConstraint(name="uq_merchant_rule",columnNames={"user_id","merchant_key","transaction_type"}))
public class MerchantRule extends BaseEntity {
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="user_id",nullable=false) private UserAccount owner;
    @Column(name="merchant_key",nullable=false,length=255) private String merchantKey;
    @Column(name="merchant_display",nullable=false,length=255) private String merchantDisplay;
    @Enumerated(EnumType.STRING) @Column(name="transaction_type",nullable=false,length=12) private TransactionType type;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="category_id",nullable=false) private Category category;
    protected MerchantRule() {}
    public MerchantRule(UserAccount owner,String key,String display,TransactionType type,Category category) {
        this.owner=owner;merchantKey=key;merchantDisplay=display;this.type=type;this.category=category;
    }
    public String getMerchantKey(){return merchantKey;}
    public String getMerchantDisplay(){return merchantDisplay;}
    public TransactionType getType(){return type;}
    public Category getCategory(){return category;}
    public void correct(String display,Category category){merchantDisplay=display;this.category=category;}
}
