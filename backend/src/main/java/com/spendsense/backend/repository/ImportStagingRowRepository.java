package com.spendsense.backend.repository;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import com.spendsense.backend.entity.ImportStagingRow;
public interface ImportStagingRowRepository extends JpaRepository<ImportStagingRow,UUID> {
    interface Receipt {String getFingerprint();String getReferenceHash();Integer getRowNumber();}
    @org.springframework.data.jpa.repository.Query("select distinct r.fingerprint as fingerprint,r.referenceHash as referenceHash from ImportStagingRow r where r.batch.owner.id=:owner and r.outcome='INSERTED' and (r.referenceHash in :refs or r.fingerprint in :fps)")
    List<Receipt> matchingReceipts(@org.springframework.data.repository.query.Param("owner") UUID owner,
        @org.springframework.data.repository.query.Param("refs") Collection<String> refs,@org.springframework.data.repository.query.Param("fps") Collection<String> fps);
    @org.springframework.data.jpa.repository.Query("select distinct r.rowNumber as rowNumber,r.fingerprint as fingerprint from ImportStagingRow r where r.batch.owner.id=:owner and r.outcome='INSERTED' and r.batch.fileHash=:file and r.batch.mappingHash=:mapping")
    List<Receipt> fileReceipts(@org.springframework.data.repository.query.Param("owner") UUID owner,
        @org.springframework.data.repository.query.Param("file") String file,@org.springframework.data.repository.query.Param("mapping") String mapping);
    List<ImportStagingRow> findAllByBatch_IdOrderByRowNumberAsc(UUID batch);
    void deleteAllByBatch_Id(UUID batch);
}
