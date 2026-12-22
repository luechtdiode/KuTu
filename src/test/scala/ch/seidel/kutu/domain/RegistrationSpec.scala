package ch.seidel.kutu.domain

import ch.seidel.kutu.base.KuTuBaseSpec

import java.util.UUID

class RegistrationSpec extends KuTuBaseSpec {
  val testwettkampf = insertGeTuWettkampf("TestGetuWK", 2)
  val testwettkampf2 = insertGeTuWettkampf("TestGetuWK2", 2)
  val myverysecretpassword = "vkyvf%gMnvXs"
  var registration: Option[Registration] = None

  def createTestRegistration = {
    registration = registration match {
      case None =>
        Some(createRegistration(NewRegistration(
          testwettkampf.id,
          "Verein-1", "Verband-1",
          "TestResponsibleName", "TestResponsibleSurname",
          "0796664420", "a@b.com", myverysecretpassword)))
      case Some(r) => Some(r)
    }
    registration.get
  }

  private def createRegistrationWithClub(name: String, vereinId: Option[Long]): Registration = {
    val reg = createRegistration(NewRegistration(
      testwettkampf.id,
      name, "Verband-1",
      "TestResponsibleName", "TestResponsibleSurname",
      "0796664420", s"$name@example.com", myverysecretpassword))
    updateRegistration(reg.copy(vereinId = vereinId))
  }

  def createTestAthletRegistration(reg: Registration, withMedia: Option[MediaAdmin] = Some(MediaAdmin("1", "life-is-life.mp3", "mp3", 0, "", "", 0)), team: Option[Int] = None, reserve: Int = 0) = {
    val teamText = team match {
      case Some(n) => s"-Team$n"
      case None => ""
    }
    createAthletRegistration(AthletRegistration(0, reg.id, None, "M", "Tester", s"Test$teamText", "2010-05-05", 20, 0, None, team, withMedia, reserve = reserve))
  }

  "registration" should {
    "create" in {
      val reg = createTestRegistration
      assert(reg.id > 0L)
      assert(reg.vereinId === None)
    }

    "updateRegistration" in {
      val reg = createTestRegistration
      val updatedRegistration = updateRegistration(reg.copy(
        vereinId = Some(1L),
        verband = "Other Verband"))
      updatedRegistration.id should ===(reg.id)
      updatedRegistration.vereinId should ===(Some(1L))
      updatedRegistration.verband should ===("Other Verband")
    }

    "add athlet-registration" in {
      val reg = createTestRegistration
      val athletRegistration: AthletRegistration = createTestAthletRegistration(reg)
      assert(athletRegistration.id > 0L)
      athletRegistration.vereinregistrationId should ===(reg.id)
      athletRegistration.name should ===("Tester")
      athletRegistration.reserve should ===(0)
    }

    "add athlet-registration with team and reserve" in {
      val reg = createTestRegistration
      val athletRegistration: AthletRegistration = createTestAthletRegistration(reg, team=Some(1), reserve = 1)
      assert(athletRegistration.id > 0L)
      athletRegistration.vereinregistrationId should ===(reg.id)
      athletRegistration.name should ===("Tester")
      athletRegistration.team should ===(Some(1))
      athletRegistration.reserve should ===(1)
    }

    "selectAthletRegistration" in {
      val registration = createTestRegistration
      val athletRegistration: AthletRegistration = createTestAthletRegistration(registration)
      val selectedregistration = selectAthletRegistration(athletRegistration.id)
      selectedregistration.id should ===(athletRegistration.id)
      selectedregistration.reserve should ===(0)
    }

    "selectAthletRegistrations with team" in {
      val registration = createTestRegistration
      val athletRegistration: AthletRegistration = createTestAthletRegistration(registration, team=Some(1), reserve = 1)
      val registrations = selectAthletRegistrations(registration.id)
      registrations should not be empty
      assert(registrations.exists(r => r.id === athletRegistration.id) === true)
      assert(registrations.exists(r => r.id === athletRegistration.id && r.reserve == 1) === true)
    }

    "delete AthletRegistration" in {
      val registration = createTestRegistration
      val athletRegistration: AthletRegistration = createTestAthletRegistration(registration, reserve = 1)
      deleteAthletRegistration(athletRegistration.id)
      val registrations = selectAthletRegistrations(registration.id)
      // registrations shouldBe empty
      assert(registrations.exists(r => r.id === athletRegistration.id) === false)
    }

    "auto-approve similar registration as already registered for earlier competitions" in {
      val reg = createTestRegistration
      updateRegistration(reg.copy(
        vereinId = Some(1L),
        verband = "Verband-1"))
      val sedondRegistration = createRegistration(NewRegistration(
        testwettkampf2.id,
        "Verein-1", "Verband-1",
        "TestResponsibleName", "TestResponsibleSurname",
        "0796664420", "a@b.com", myverysecretpassword))
      sedondRegistration.vereinId should ===(Some(1L))
    }

    "auto-approve similar athlet-registration as already registered for earlier competitions" in {
      val reg = createTestRegistration
      updateRegistration(reg.copy(
        vereinId = Some(1L),
        verband = "Verband-1"))
      val athlet1 = createTestAthletRegistration(reg, reserve = 1)
      updateAthletRegistration(athlet1.copy(athletId = Some(1L), reserve = 2))

      val secondRegistration = try {
        selectRegistrationsOfWettkampf(UUID.fromString(testwettkampf2.uuid.get)).filter(r => r.vereinId.contains(1L)).head
      } catch {
        case e: Exception =>
        createRegistration(NewRegistration(
          testwettkampf2.id,
          "Verein-1", "Verband-1",
          "TestResponsibleName", "TestResponsibleSurname",
          "0796664420", "a@b.com", myverysecretpassword))
      }
      val athlet2 = createAthletRegistration(
        AthletRegistration(0, secondRegistration.id, None,
          "M", "Tester", "Test", "2010-05-05", 20, 0, None, None, Some(MediaAdmin("1", "life-is-life.mp3", "mp3", 0, "", "", 0))))
      athlet2.athletId should ===(Some(1L))

      val updated = updateAthletRegistration(athlet2.copy(reserve = 3)).get
      updated.reserve should ===(3)
    }

    "treat same-name athletes in different clubs as different people when creating registrations" in {
      val clubA = createVerein("RegistrationClubA", Some("RegistrationVerband"))
      val clubB = createVerein("RegistrationClubB", Some("RegistrationVerband"))
      val regA = createRegistrationWithClub("RegistrationTargetA", Some(clubA))
      val regB = createRegistrationWithClub("RegistrationSourceB", Some(clubB))
      val birthdate = Some(java.sql.Date.valueOf("2010-05-05"))
      val athleteA = insertAthlete(Athlet(clubA).copy(name = "SameName", vorname = "SameFirstName", gebdat = birthdate))
      val athleteB = insertAthlete(Athlet(clubB).copy(name = "SameName", vorname = "SameFirstName", gebdat = birthdate))

      createAthletRegistration(AthletRegistration(
        0, regB.id, Some(athleteB.id), "M", "SameName", "SameFirstName", "2010-05-05", 20, 0, None, None, None
      ))
      val unlinkedRegistration = createAthletRegistration(AthletRegistration(
        0, regA.id, None, "M", "SameName", "SameFirstName", "2010-05-05", 20, 0, None, None, None
      ))
      val registration = createAthletRegistration(AthletRegistration(
        0, regA.id, Some(athleteA.id), "M", "SameName", "SameFirstName", "2010-05-05", 20, 0, None, None, None
      ))

      unlinkedRegistration.athletId shouldBe None
      registration.athletId should ===(Some(athleteA.id))
    }

    "treat same-name athletes in different clubs as different people when updating registrations" in {
      val clubA = createVerein("UpdateRegistrationClubA", Some("RegistrationVerband"))
      val clubB = createVerein("UpdateRegistrationClubB", Some("RegistrationVerband"))
      val regA = createRegistrationWithClub("UpdateRegistrationTargetA", Some(clubA))
      val regB = createRegistrationWithClub("UpdateRegistrationSourceB", Some(clubB))
      val birthdate = Some(java.sql.Date.valueOf("2010-05-05"))
      val athleteA = insertAthlete(Athlet(clubA).copy(name = "UpdateSameName", vorname = "UpdateSameFirstName", gebdat = birthdate))
      val athleteB = insertAthlete(Athlet(clubB).copy(name = "UpdateSameName", vorname = "UpdateSameFirstName", gebdat = birthdate))
      val targetRegistration = createAthletRegistration(AthletRegistration(
        0, regA.id, Some(athleteA.id), "M", "UpdateSameName", "UpdateSameFirstName", "2010-05-05", 20, 0, None, None, None
      ))
      createAthletRegistration(AthletRegistration(
        0, regB.id, Some(athleteB.id), "M", "UpdateSameName", "UpdateSameFirstName", "2010-05-05", 20, 0, None, None, None
      ))

      updateAthletRegistration(targetRegistration.copy(reserve = 1)).get.reserve should ===(1)
    }

    "keep cross-club identity checks when the registration has no club" in {
      val club = createVerein("UnassignedRegistrationSourceClub", Some("RegistrationVerband"))
      val regWithClub = createRegistrationWithClub("UnassignedRegistrationSource", Some(club))
      val regWithoutClub = createRegistrationWithClub("UnassignedRegistrationTarget", None)
      val birthdate = Some(java.sql.Date.valueOf("2010-05-05"))
      val athleteWithClub = insertAthlete(Athlet(club).copy(name = "UnassignedSameName", vorname = "UnassignedSameFirstName", gebdat = birthdate))
      val athleteWithoutClub = insertAthlete(Athlet().copy(name = "UnassignedSameName", vorname = "UnassignedSameFirstName", gebdat = birthdate))
      createAthletRegistration(AthletRegistration(
        0, regWithClub.id, Some(athleteWithClub.id), "M", "UnassignedSameName", "UnassignedSameFirstName", "2010-05-05", 20, 0, None, None, None
      ))

      an[IllegalArgumentException] should be thrownBy {
        createAthletRegistration(AthletRegistration(
          0, regWithoutClub.id, Some(athleteWithoutClub.id), "M", "UnassignedSameName", "UnassignedSameFirstName", "2010-05-05", 20, 0, None, None, None
        ))
      }
    }

    "selectRegistrations" in {
      val registrationId = createTestRegistration.id
      val registrations = selectRegistrations()
      registrations should not be empty
      assert(registrations.exists(r => r.id === registrationId) === true)
    }

    "selectRegistrations by wettkampf" in {
      val registrationId = createTestRegistration.id
      val registrations = selectRegistrationsOfWettkampf(testwettkampf.uuid.map(UUID.fromString).get)
      registrations should not be empty
      assert(registrations.exists(r => r.id === registrationId) === true)
    }

    "delete" in {
      val registrationToDelete = createTestRegistration
      val idToDelete = registrationToDelete.id
      deleteRegistration(idToDelete)
      val remainingId = selectRegistrations().filter(id => id === idToDelete)
      remainingId.size shouldBe 0
      registration = None
    }

    "delete all from competition" in {
      val registrationToDelete = createTestRegistration
      val idToDelete = registrationToDelete.id
      deleteRegistrations(testwettkampf.uuid.map(UUID.fromString).get)
      val remainingId = selectRegistrations().filter(id => id === idToDelete)
      remainingId.size shouldBe 0
      registration = None
    }
  }

}