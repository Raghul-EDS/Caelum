package com.rseeliyur.caelum.db;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface LocalLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(LocalLogEntity log);

    @Query("SELECT * FROM app_logs WHERE uploaded = 0 AND logId NOT IN (:failedIds) ORDER BY timestamp ASC LIMIT 200")
    List<LocalLogEntity> getPending(List<String> failedIds);

    @Query("SELECT * FROM app_logs ORDER BY timestamp DESC LIMIT 500")
    List<LocalLogEntity> getRecent();

    @Query("UPDATE app_logs SET uploaded = 1 WHERE logId = :logId")
    void markUploaded(String logId);

    @Query("DELETE FROM app_logs WHERE uploaded = 1 AND logId NOT IN (SELECT logId FROM app_logs WHERE uploaded = 1 ORDER BY timestamp DESC LIMIT 500)")
    void trim();
}
