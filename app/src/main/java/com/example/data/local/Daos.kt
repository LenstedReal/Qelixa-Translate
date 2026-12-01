package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationHistoryDao {
    @Query("SELECT * FROM translation_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<TranslationHistoryEntity>>

    @Query("SELECT * FROM translation_history WHERE isFavorite = 1 ORDER BY timestamp DESC")
    fun getFavoriteHistory(): Flow<List<TranslationHistoryEntity>>

    @Query(
        """
        SELECT * FROM translation_history 
        WHERE (sourceText LIKE '%' || :query || '%' OR translatedText LIKE '%' || :query || '%' OR notes LIKE '%' || :query || '%')
        ORDER BY timestamp DESC
        """
    )
    fun searchHistory(query: String): Flow<List<TranslationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(item: TranslationHistoryEntity): Long

    @Query("UPDATE translation_history SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("DELETE FROM translation_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translation_history")
    suspend fun clearAllHistory()

    @Query("SELECT COUNT(*) FROM translation_history")
    suspend fun countHistory(): Int
}

@Dao
interface GlossaryDao {
    @Query("SELECT * FROM glossary_terms ORDER BY sourceTerm ASC")
    fun getAllTerms(): Flow<List<GlossaryTermEntity>>

    @Query("SELECT * FROM glossary_terms ORDER BY sourceTerm ASC")
    suspend fun getAllTermsOnce(): List<GlossaryTermEntity>

    @Query("SELECT * FROM glossary_terms WHERE isActive = 1 ORDER BY LENGTH(sourceTerm) DESC")
    suspend fun getActiveTermsOnce(): List<GlossaryTermEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTerm(term: GlossaryTermEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTerms(terms: List<GlossaryTermEntity>)

    @Update
    suspend fun updateTerm(term: GlossaryTermEntity)

    @Query("UPDATE glossary_terms SET isActive = :isActive WHERE id = :id")
    suspend fun setTermActive(id: Long, isActive: Boolean)

    @Query("DELETE FROM glossary_terms WHERE id = :id")
    suspend fun deleteTermById(id: Long)

    @Query("DELETE FROM glossary_terms")
    suspend fun clearAllTerms()

    @Query("SELECT COUNT(*) FROM glossary_terms")
    suspend fun countTerms(): Int
}
