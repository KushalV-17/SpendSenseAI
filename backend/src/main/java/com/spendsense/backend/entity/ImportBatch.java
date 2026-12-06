package com.spendsense.backend.entity;

import java.time.Instant;
import jakarta.persistence.*;

@Entity
@Table(name="import_batches", uniqueConstraints=@UniqueConstraint(name="uq_import_idempotency",columnNames={"user_id","idempotency_key"}))
public class ImportBatch extends BaseEntity {
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="user_id",nullable=false)
    private UserAccount owner;
    @Column(name="file_name",nullable=false,length=255) private String fileName;
    @Column(name="file_hash",nullable=false,length=64) private String fileHash;
    @Column(name="headers_json",nullable=false,columnDefinition="text") private String headersJson;
    @Column(name="total_rows",nullable=false) private int totalRows;
    @Column(nullable=false,length=16) private String status="UPLOADED";
    @Column(name="expires_at",nullable=false) private Instant expiresAt;
    @Column(name="mapping_json",columnDefinition="text") private String mappingJson;
    @Column(name="mapping_hash",length=64) private String mappingHash;
    @Column(name="account_label",length=120) private String accountLabel;
    @Column(name="preview_version",nullable=false) private int previewVersion;
    @Column(name="idempotency_key",length=120) private String idempotencyKey;
    @Column(name="request_hash",length=64) private String requestHash;
    @Column(name="result_json",columnDefinition="text") private String resultJson;
    @Column(name="confirmed_at") private Instant confirmedAt;
    protected ImportBatch() {}
    public ImportBatch(UserAccount owner,String name,String hash,String headers,int total,Instant expiry) {
        this.owner=owner;fileName=name;fileHash=hash;headersJson=headers;totalRows=total;expiresAt=expiry;
    }
    public UserAccount getOwner(){return owner;}
    public String getFileName(){return fileName;}
    public String getFileHash(){return fileHash;}
    public String getHeadersJson(){return headersJson;}
    public int getTotalRows(){return totalRows;}
    public String getStatus(){return status;}
    public Instant getExpiresAt(){return expiresAt;}
    public String getMappingJson(){return mappingJson;}
    public String getMappingHash(){return mappingHash;}
    public String getAccountLabel(){return accountLabel;}
    public int getPreviewVersion(){return previewVersion;}
    public String getIdempotencyKey(){return idempotencyKey;}
    public String getRequestHash(){return requestHash;}
    public String getResultJson(){return resultJson;}
    public Instant getConfirmedAt(){return confirmedAt;}
    public void mapped(String json,String hash,String account){mappingJson=json;mappingHash=hash;accountLabel=account;previewVersion++;status="PREVIEWED";}
    public void completed(String key,String request,String result,Instant now){idempotencyKey=key;requestHash=request;resultJson=result;confirmedAt=now;status="CONFIRMED";}
    public void close(String state){status=state;}
}
