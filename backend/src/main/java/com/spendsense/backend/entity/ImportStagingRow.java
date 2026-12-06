package com.spendsense.backend.entity;

import jakarta.persistence.*;

@Entity
@Table(name="import_staging_rows",uniqueConstraints=@UniqueConstraint(name="uq_import_row",columnNames={"batch_id","row_number"}))
public class ImportStagingRow extends BaseEntity {
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="batch_id",nullable=false)
    private ImportBatch batch;
    @Column(name="row_number",nullable=false) private int rowNumber;
    @Column(name="raw_json",columnDefinition="text") private String rawJson;
    @Column(name="preview_json",columnDefinition="text") private String previewJson;
    @Column(length=64) private String fingerprint;
    @Column(name="reference_hash",length=64) private String referenceHash;
    @Column(nullable=false,length=16) private String outcome="PENDING";
    protected ImportStagingRow() {}
    public ImportStagingRow(ImportBatch batch,int row,String raw){this.batch=batch;rowNumber=row;rawJson=raw;}
    public int getRowNumber(){return rowNumber;}
    public String getRawJson(){return rawJson;}
    public String getPreviewJson(){return previewJson;}
    public String getFingerprint(){return fingerprint;}
    public String getReferenceHash(){return referenceHash;}
    public String getOutcome(){return outcome;}
    public void mapped(String json,String fp,String reference){previewJson=json;fingerprint=fp;referenceHash=reference;}
    public void finish(String outcome){this.outcome=outcome;rawJson=null;}
}
