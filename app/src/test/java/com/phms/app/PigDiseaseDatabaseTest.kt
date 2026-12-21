package com.phms.app

import com.phms.app.domain.engine.DiseaseCategory
import com.phms.app.domain.engine.PigDiseaseDatabase
import com.phms.app.domain.engine.SwineVaccinationProtocols
import org.junit.Assert.*
import org.junit.Test

class PigDiseaseDatabaseTest {

    @Test
    fun allDiseases_haveUniqueIdsCompleteClinicalFieldsAndValidProtocolLinks() {
        val diseases = PigDiseaseDatabase.diseases
        assertTrue("Expected at least 20 comprehensive swine diseases", diseases.size >= 20)

        val ids = diseases.map { it.id }
        assertEquals("Disease IDs must be unique", ids.size, ids.distinct().size)

        diseases.forEach { d ->
            assertTrue("Disease ${d.id} missing name", d.name.isNotBlank())
            assertTrue("Disease ${d.id} missing summary", d.summary.isNotBlank())
            assertTrue("Disease ${d.id} missing signsAndSymptoms", d.signsAndSymptoms.isNotEmpty())
            assertTrue("Disease ${d.id} missing detailedCause", d.detailedCause.isNotBlank())
            assertTrue("Disease ${d.id} missing transmission", d.transmission.isNotBlank())
            assertTrue("Disease ${d.id} missing prevention", d.prevention.isNotEmpty())
            assertTrue("Disease ${d.id} missing medicationAndManagement", d.medicationAndManagement.isNotEmpty())
            assertTrue("Disease ${d.id} missing typicalWithdrawalNote", d.typicalWithdrawalNote.isNotBlank())
            assertTrue("Disease ${d.id} missing vetActionTrigger", d.vetActionTrigger.isNotBlank())
            d.linkedProtocolId?.let { pid ->
                assertNotNull("Linked protocol $pid for ${d.id} must exist", SwineVaccinationProtocols.findById(pid))
            }
        }
    }

    @Test
    fun filter_matchesByCategoryNotifiableAndSymptomOrMedicationKeywords() {
        val viral = PigDiseaseDatabase.filter(DiseaseCategory.VIRAL, notifiableOnly = false, query = "")
        assertTrue(viral.isNotEmpty())
        assertTrue(viral.all { it.category == DiseaseCategory.VIRAL })

        val notifiable = PigDiseaseDatabase.filter(DiseaseCategory.ALL, notifiableOnly = true, query = "")
        val notifiableIds = notifiable.map { it.id }.toSet()
        assertEquals(setOf("asf", "csf", "fmd"), notifiableIds)

        val diamondQuery = PigDiseaseDatabase.filter(DiseaseCategory.ALL, notifiableOnly = false, query = "diamond")
        assertTrue(diamondQuery.any { it.id == "erysipelas" })

        val toltrazurilQuery = PigDiseaseDatabase.filter(DiseaseCategory.ALL, notifiableOnly = false, query = "toltrazuril")
        assertTrue(toltrazurilQuery.any { it.id == "coccidiosis" })

        val coughQuery = PigDiseaseDatabase.filter(DiseaseCategory.ALL, notifiableOnly = false, query = "cough")
        assertTrue(coughQuery.any { it.id == "mycoplasma" })
        assertTrue(coughQuery.any { it.id == "swine_flu" })
    }
}
