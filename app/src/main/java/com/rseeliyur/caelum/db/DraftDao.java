package com.rseeliyur.caelum.db;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface DraftDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertDraft(DraftEntity draft);

    @Query("SELECT * FROM drafts WHERE type = :type ORDER BY updatedAt DESC")
    LiveData<List<DraftEntity>> getDraftsByType(String type);

    @Query("SELECT * FROM drafts WHERE type = :type ORDER BY updatedAt ASC")
    List<DraftEntity> getDraftsByTypeSync(String type);

    @Query("SELECT COUNT(*) FROM drafts WHERE type = :type")
    int countByType(String type);

    @Query("SELECT * FROM drafts WHERE draftId = :id")
    DraftEntity getDraftById(String id);

    @Delete
    void deleteDraft(DraftEntity draft);
}
