package com.mnu.voice.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mnu.voice.data.entity.PhoneNumber

@Dao
interface PhoneNumberDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(phone: PhoneNumber): Long

    @Query("SELECT * FROM Phone_Number WHERE phone_number = :number LIMIT 1")
    suspend fun findByNumber(number: String): PhoneNumber?

    @Query("SELECT * FROM Phone_Number WHERE phone_id = :phoneId LIMIT 1")
    suspend fun findById(phoneId: Long): PhoneNumber?

    /**
     * 들어온 번호가 '피싱(is_scam=1)'으로 기록돼 있는지 확인.
     * 저장된 번호에 하이픈/공백이 섞여 있을 수 있어 SQL에서 제거 후 비교한다.
     * :digits 에는 숫자만 남긴 번호를 넘긴다. (정규화는 호출부에서)
     */
    @Query(
        """
        SELECT * FROM Phone_Number
        WHERE is_scam = 1
          AND REPLACE(REPLACE(REPLACE(phone_number, '-', ''), ' ', ''), '+82', '0') = :digits
        LIMIT 1
        """
    )
    suspend fun findScamByDigits(digits: String): PhoneNumber?

    /**
     * 위와 동일하지만 suspend 가 아닌 blocking 버전.
     * Java 코드(CallReceiver)에서 별도 스레드로 호출하기 위함.
     */
    @Query(
        """
        SELECT * FROM Phone_Number
        WHERE is_scam = 1
          AND REPLACE(REPLACE(REPLACE(phone_number, '-', ''), ' ', ''), '+82', '0') = :digits
        LIMIT 1
        """
    )
    fun findScamByDigitsBlocking(digits: String): PhoneNumber?

    @Query("UPDATE Phone_Number SET is_scam = :isScam WHERE phone_id = :phoneId")
    suspend fun updateIsScam(phoneId: Long, isScam: Boolean)

    /**
     * 동일 전화번호가 있으면 phone_id 반환, 없으면 새로 insert 후 반환.
     * Analysis row를 만들기 전에 항상 이걸 거치도록 한다.
     */
    suspend fun ensureExists(number: String, isScam: Boolean, now: Long): Long {
        val existing = findByNumber(number)
        if (existing != null) {
            if (existing.isScam != isScam) {
                updateIsScam(existing.phoneId, isScam)
            }
            return existing.phoneId
        }
        return insert(
            PhoneNumber(
                phoneNumber = number,
                isScam = isScam,
                createdAt = now
            )
        )
    }
}
