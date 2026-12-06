package com.spendsense.backend.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.spendsense.backend.enums.CategorisationSource;
import com.spendsense.backend.enums.TransactionSource;
import com.spendsense.backend.enums.TransactionType;
import jakarta.persistence.Column;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "transactions", check = @CheckConstraint(
		constraint = "amount > 0 AND (categorisation_confidence IS NULL OR categorisation_confidence BETWEEN 0 AND 1)"))
public class TransactionRecord extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserAccount owner;

	@Column(name = "transaction_date", nullable = false)
	private LocalDate transactionDate;

	@Column(nullable = false, precision = 18, scale = 2)
	private BigDecimal amount;

	@Column(nullable = false, length = 3, columnDefinition = "char(3)")
	@JdbcTypeCode(SqlTypes.CHAR)
	private String currency = "INR";

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 12)
	private TransactionType type;

	@Column(name = "description_original", nullable = false, columnDefinition = "text")
	private String descriptionOriginal;

    @Column(name="merchant_match_key",length=255)
    private String merchantMatchKey;
	@Column(name = "merchant_normalised", length = 255)
	private String merchantNormalised;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "category_id")
	private Category category;

	@Enumerated(EnumType.STRING)
	@Column(name = "categorisation_source", nullable = false, length = 20)
	private CategorisationSource categorisationSource = CategorisationSource.UNRESOLVED;

	@Column(name = "categorisation_confidence", precision = 4, scale = 3)
	private BigDecimal categorisationConfidence;

	@Column(name = "needs_review", nullable = false)
	private boolean needsReview;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 12)
	private TransactionSource source = TransactionSource.MANUAL;

	@Column(name = "import_batch_id")
	private UUID importBatchId;

	@Column(name = "account_label", length = 120)
	private String accountLabel;

	@Column(name = "reference_hash", length = 128)
	private String referenceHash;

	@Column(length = 128)
	private String fingerprint;

	@Column(columnDefinition = "text")
	private String notes;

	protected TransactionRecord() {}

	public TransactionRecord(UserAccount owner, LocalDate transactionDate, BigDecimal amount,
			TransactionType type, String descriptionOriginal) {
		this(owner, null, transactionDate, amount, type, descriptionOriginal);
	}

	public TransactionRecord(UserAccount owner, Category category, LocalDate transactionDate, BigDecimal amount,
			TransactionType type, String descriptionOriginal) {
		this.owner = owner;
		this.category = category;
		this.transactionDate = transactionDate;
		this.amount = amount;
		this.type = type;
		this.descriptionOriginal = descriptionOriginal;
	}

    public void imported(UUID batch,String account,String fingerprint,String reference) {
        this.importBatchId=batch;this.accountLabel=account;this.fingerprint=fingerprint;this.referenceHash=reference;
        this.source=TransactionSource.CSV_IMPORT;this.needsReview=true;
    }

    public void updateEditableFields(LocalDate date, BigDecimal amount, TransactionType type,
            String description, Category category) {
        this.transactionDate = date;
        this.amount = amount;
        this.type = type;
        this.descriptionOriginal = description;
        this.category = category;
        this.categorisationConfidence = category == null ? null : new BigDecimal("1.000");
        this.categorisationSource = category == null ? CategorisationSource.UNRESOLVED : CategorisationSource.MANUAL;
        this.needsReview = category == null || type == TransactionType.UNKNOWN;
    }

    public void categorised(Category category,CategorisationSource source,BigDecimal confidence,boolean review) {
        this.category=category;this.categorisationSource=source;this.categorisationConfidence=confidence;this.needsReview=review;
    }
    public String getMerchantMatchKey(){return merchantMatchKey;}
    public void setMerchantMatchKey(String key){merchantMatchKey=key;}
    public BigDecimal getCategorisationConfidence(){return categorisationConfidence;}

	public UserAccount getOwner() { return owner; }
	public LocalDate getTransactionDate() { return transactionDate; }
	public BigDecimal getAmount() { return amount; }
	public String getCurrency() { return currency; }
	public TransactionType getType() { return type; }
	public String getDescriptionOriginal() { return descriptionOriginal; }
	public String getMerchantNormalised() { return merchantNormalised; }
	public Category getCategory() { return category; }
	public CategorisationSource getCategorisationSource() { return categorisationSource; }
	public boolean isNeedsReview() { return needsReview; }
	public TransactionSource getSource() { return source; }
	public String getAccountLabel() { return accountLabel; }
	public String getNotes() { return notes; }

	public void setMerchantNormalised(String merchantNormalised) { this.merchantNormalised = merchantNormalised; }
	public void setAccountLabel(String accountLabel) { this.accountLabel = accountLabel; }
	public void setNotes(String notes) { this.notes = notes; }
	public void setCategorisationSource(CategorisationSource categorisationSource) {
		this.categorisationSource = categorisationSource;
	}
	public void setNeedsReview(boolean needsReview) { this.needsReview = needsReview; }
}
