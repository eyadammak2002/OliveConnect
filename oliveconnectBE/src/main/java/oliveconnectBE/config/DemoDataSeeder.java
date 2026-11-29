package oliveconnectBE.config;

import oliveconnectBE.dao.DiagnosisRepository;
import oliveconnectBE.dao.FarmerRepository;
import oliveconnectBE.dao.HarvestRequestLookupRepository;
import oliveconnectBE.dao.InvitationTokenRepository;
import oliveconnectBE.dao.MillRepository;
import oliveconnectBE.dao.NotificationRepository;
import oliveconnectBE.dao.OrchardRepository;
import oliveconnectBE.dao.ReceiptByMillDayRepository;
import oliveconnectBE.dao.ReceiptByTourRepository;
import oliveconnectBE.dao.RegistrationRequestRepository;
import oliveconnectBE.dao.UserByEmailRepository;
import oliveconnectBE.dao.UserRepository;
import oliveconnectBE.entities.Diagnosis;
import oliveconnectBE.entities.DiagnosisKey;
import oliveconnectBE.entities.Farmer;
import oliveconnectBE.entities.HarvestRequest;
import oliveconnectBE.entities.HarvestRequestKey;
import oliveconnectBE.entities.HarvestRequestLookup;
import oliveconnectBE.entities.InvitationToken;
import oliveconnectBE.entities.Mill;
import oliveconnectBE.entities.Notification;
import oliveconnectBE.entities.NotificationKey;
import oliveconnectBE.entities.Orchard;
import oliveconnectBE.entities.OrchardKey;
import oliveconnectBE.entities.ReceiptByMillDay;
import oliveconnectBE.entities.ReceiptByMillDayKey;
import oliveconnectBE.entities.ReceiptByTour;
import oliveconnectBE.entities.ReceiptByTourKey;
import oliveconnectBE.entities.RegistrationRequest;
import oliveconnectBE.entities.Resource;
import oliveconnectBE.entities.Tour;
import oliveconnectBE.entities.User;
import oliveconnectBE.entities.UserByEmail;
import oliveconnectBE.entities.enums.AgriculturalStatus;
import oliveconnectBE.entities.enums.DiagnosisStatus;
import oliveconnectBE.entities.enums.EquipmentType;
import oliveconnectBE.entities.enums.HarvestRequestStatus;
import oliveconnectBE.entities.enums.HarvestRequestType;
import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;
import oliveconnectBE.entities.enums.ReceiptQuality;
import oliveconnectBE.entities.enums.RegistrationRequestStatus;
import oliveconnectBE.entities.enums.ResourceCategory;
import oliveconnectBE.entities.enums.Role;
import oliveconnectBE.entities.enums.TourStatus;
import oliveconnectBE.entities.udt.AlertSummary;
import oliveconnectBE.entities.udt.ResourceSnapshot;
import oliveconnectBE.entities.udt.TourStop;
import oliveconnectBE.service.impl.OliveVarietyCatalogInitializer;
import oliveconnectBE.service.impl.PressoirCatalogInitializer;
import oliveconnectBE.service.impl.PressoirLinkService;
import oliveconnectBE.service.impl.ResourceStore;
import oliveconnectBE.service.impl.TourProjectionWriter;
import oliveconnectBE.service.impl.WeatherServiceImpl;
import oliveconnectBE.service.interfaces.HarvestRequestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static oliveconnectBE.entities.ResourceAttributes.BENNE_TYPE;
import static oliveconnectBE.entities.ResourceAttributes.BRAND;
import static oliveconnectBE.entities.ResourceAttributes.CAPACITY_TONS;
import static oliveconnectBE.entities.ResourceAttributes.EQUIPMENT_TYPE;
import static oliveconnectBE.entities.ResourceAttributes.LAST_RESTOCKED_AT;
import static oliveconnectBE.entities.ResourceAttributes.LOW_STOCK_THRESHOLD;
import static oliveconnectBE.entities.ResourceAttributes.MODEL;
import static oliveconnectBE.entities.ResourceAttributes.PHONE;
import static oliveconnectBE.entities.ResourceAttributes.POWER_HP;
import static oliveconnectBE.entities.ResourceAttributes.QUANTITY;
import static oliveconnectBE.entities.ResourceAttributes.REGISTRATION_NUMBER;
import static oliveconnectBE.entities.ResourceAttributes.SPECIALTY;

/**
 * Jeu de données de démonstration couvrant toutes les tables Cassandra.
 * <p>
 * Exécuté une seule fois : rien n'est écrit si l'utilisateur {@value #MARKER_EMAIL} existe déjà.
 * Les dates sont calculées par rapport au jour du lancement (tournées passées, en cours et à venir).
 * Les tables météo (weather_data, weather_alerts, agricultural_recommendations) sont remplies
 * par {@link WeatherServiceImpl} via Open-Meteo pour chaque verger géolocalisé.
 * Désactivable avec {@code SEED_DEMO_DATA=false}.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class DemoDataSeeder implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "Demo@2026";
    public static final String DEMO_INVITATION_TOKEN = "demo-invitation-token-oliveconnect";
    private static final String MARKER_EMAIL = "admin@oliveconnect.test";
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final boolean enabled;
    private final Path diagnosisImageDirectory;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository users;
    private final UserByEmailRepository usersByEmail;
    private final FarmerRepository farmers;
    private final OrchardRepository orchards;
    private final RegistrationRequestRepository registrations;
    private final InvitationTokenRepository invitations;
    private final ResourceStore resources;
    private final MillRepository mills;
    private final HarvestRequestService harvestRequests;
    private final HarvestRequestLookupRepository lookups;
    private final TourProjectionWriter tours;
    private final ReceiptByMillDayRepository receiptsByMillDay;
    private final ReceiptByTourRepository receiptsByTour;
    private final NotificationRepository notifications;
    private final DiagnosisRepository diagnoses;
    private final OliveVarietyCatalogInitializer varietyCatalog;
    private final PressoirCatalogInitializer pressoirCatalog;
    private final PressoirLinkService pressoirLink;
    private final WeatherServiceImpl weather;

    private LocalDate today;
    private Instant now;

    public DemoDataSeeder(@Value("${app.seed.demo-data:true}") boolean enabled,
                          @Value("${app.diagnosis.image-directory:./.data/diagnoses}") String diagnosisImageDirectory,
                          PasswordEncoder passwordEncoder, UserRepository users, UserByEmailRepository usersByEmail,
                          FarmerRepository farmers, OrchardRepository orchards,
                          RegistrationRequestRepository registrations, InvitationTokenRepository invitations,
                          ResourceStore resources, MillRepository mills, HarvestRequestService harvestRequests,
                          HarvestRequestLookupRepository lookups, TourProjectionWriter tours,
                          ReceiptByMillDayRepository receiptsByMillDay, ReceiptByTourRepository receiptsByTour,
                          NotificationRepository notifications, DiagnosisRepository diagnoses,
                          OliveVarietyCatalogInitializer varietyCatalog, PressoirCatalogInitializer pressoirCatalog,
                          PressoirLinkService pressoirLink, WeatherServiceImpl weather) {
        this.enabled = enabled;
        this.diagnosisImageDirectory = Path.of(diagnosisImageDirectory).toAbsolutePath().normalize();
        this.passwordEncoder = passwordEncoder;
        this.users = users;
        this.usersByEmail = usersByEmail;
        this.farmers = farmers;
        this.orchards = orchards;
        this.registrations = registrations;
        this.invitations = invitations;
        this.resources = resources;
        this.mills = mills;
        this.harvestRequests = harvestRequests;
        this.lookups = lookups;
        this.tours = tours;
        this.receiptsByMillDay = receiptsByMillDay;
        this.receiptsByTour = receiptsByTour;
        this.notifications = notifications;
        this.diagnoses = diagnoses;
        this.varietyCatalog = varietyCatalog;
        this.pressoirCatalog = pressoirCatalog;
        this.pressoirLink = pressoirLink;
        this.weather = weather;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) return;
        if (usersByEmail.existsById(MARKER_EMAIL)) {
            log.info("Données de démonstration déjà présentes ({}), rien à faire.", MARKER_EMAIL);
            return;
        }
        today = LocalDate.now(TUNIS);
        now = Instant.now();
        log.info("Insertion des données de démonstration OliveConnect…");

        // Catalogues de référence (idempotents) : variétés, pressoirs et fiches mills liées.
        varietyCatalog.run(args);
        pressoirCatalog.run(args);
        pressoirLink.sync();

        // 1. Comptes (users + users_by_email)
        String passwordHash = passwordEncoder.encode(DEMO_PASSWORD);
        User admin = user(MARKER_EMAIL, "Administrateur Démo", Role.ADMIN, passwordHash, 120);
        User collectionManager = user("collecte@oliveconnect.test", "Karim Ben Salah", Role.COLLECTION_MANAGER, passwordHash, 110);
        User logisticsManager = user("logistique@oliveconnect.test", "Sami Trabelsi", Role.LOGISTICS_MANAGER, passwordHash, 110);
        User millManager = user("pressoir@oliveconnect.test", "Leila Chaabane", Role.MILL_MANAGER, passwordHash, 100);
        User leaderHichem = user("hichem.gharbi@oliveconnect.test", "Hichem Gharbi", Role.TEAM_LEADER, passwordHash, 95);
        User leaderNour = user("nour.jlassi@oliveconnect.test", "Nour Jlassi", Role.TEAM_LEADER, passwordHash, 90);

        // 2. Agriculteurs (users + farmers) et leurs vergers
        List<FarmerSeed> farmerSeeds = List.of(
                new FarmerSeed("mohamed.benali@oliveconnect.test", "Mohamed", "Ben Ali", "+216 98 112 334",
                        AgriculturalStatus.OWNER, "Domaine Ben Ali", "Sfax", "Sakiet Ezzit", "Route de Tunis km 9, Sakiet Ezzit"),
                new FarmerSeed("fatma.kallel@oliveconnect.test", "Fatma", "Kallel", "+216 22 457 810",
                        AgriculturalStatus.OWNER, "Oliveraie Kallel", "Sfax", "Agareb", "Route d'Agareb km 14"),
                new FarmerSeed("ali.feki@oliveconnect.test", "Ali", "Feki", "+216 55 301 667",
                        AgriculturalStatus.OPERATOR, "Ferme El Feki", "Mahdia", "El Jem", "Zone agricole Nord, El Jem"),
                new FarmerSeed("salma.masmoudi@oliveconnect.test", "Salma", "Masmoudi", "+216 94 778 205",
                        AgriculturalStatus.OWNER, "Jnen Masmoudi", "Sfax", "Mahrès", "Route côtière, Mahrès"),
                new FarmerSeed("youssef.ayadi@oliveconnect.test", "Youssef", "Ayadi", "+216 27 640 913",
                        AgriculturalStatus.OPERATOR, "Exploitation Ayadi", "Sousse", "Msaken", "Route de Kairouan, Msaken"));

        List<OrchardSeed> orchardSeeds = List.of(
                new OrchardSeed(0, "Verger Sakiet Nord", "Sfax", "Sakiet Ezzit", 34.8102, 10.7631, "8.5", "Chemlali", 850, OrchardStatus.HARVESTING, MaturityStatus.OPTIMAL),
                new OrchardSeed(0, "Verger Oued Chaabouni", "Sfax", "Sakiet Ezzit", 34.8231, 10.7402, "5.2", "Chemlali, Zalmati", 520, OrchardStatus.ACTIVE, MaturityStatus.OPTIMAL),
                new OrchardSeed(1, "Oliveraie Agareb Est", "Sfax", "Agareb", 34.7408, 10.5321, "12.0", "Chemlali", 1150, OrchardStatus.HARVESTING, MaturityStatus.URGENT),
                new OrchardSeed(1, "Jnen El Kallel", "Sfax", "Agareb", 34.7550, 10.5104, "4.0", "Chetoui", 380, OrchardStatus.ACTIVE, MaturityStatus.NOT_READY),
                new OrchardSeed(2, "Verger El Jem Amphithéâtre", "Mahdia", "El Jem", 35.2985, 10.7085, "15.5", "Chemlali, Chetoui", 1600, OrchardStatus.HARVESTING, MaturityStatus.OPTIMAL),
                new OrchardSeed(2, "Ferme Bir Ali", "Mahdia", "El Jem", 35.2740, 10.7350, "6.8", "Oueslati", 610, OrchardStatus.ACTIVE, MaturityStatus.OPTIMAL),
                new OrchardSeed(3, "Verger Mahrès Littoral", "Sfax", "Mahrès", 34.5302, 10.5021, "9.3", "Chemlali", 900, OrchardStatus.ACTIVE, MaturityStatus.OPTIMAL),
                new OrchardSeed(3, "Oliveraie Ennasr", "Sfax", "Mahrès", 34.5490, 10.4807, "3.1", "Zalmati", 290, OrchardStatus.INACTIVE, MaturityStatus.UNKNOWN),
                new OrchardSeed(4, "Verger Msaken Centre", "Sousse", "Msaken", 35.7310, 10.5820, "7.4", "Chetoui, Meski", 700, OrchardStatus.ACTIVE, MaturityStatus.OPTIMAL),
                new OrchardSeed(4, "Oliveraie Ayadi Sud", "Sousse", "Msaken", 35.7092, 10.5603, "10.2", "Chemlali, Chetoui", 980, OrchardStatus.HARVESTING, MaturityStatus.URGENT));

        List<User> farmerUsers = new ArrayList<>();
        Map<UUID, Farmer> farmerProfiles = new HashMap<>();
        for (FarmerSeed seed : farmerSeeds) {
            User account = user(seed.email(), seed.firstName() + " " + seed.lastName(), Role.FARMER, passwordHash, 80);
            farmerUsers.add(account);
            farmerProfiles.put(account.getId(), farmer(account, seed));
        }
        List<Orchard> orchardList = new ArrayList<>();
        for (OrchardSeed seed : orchardSeeds) {
            orchardList.add(orchard(farmerUsers.get(seed.farmerIndex()), seed));
        }
        for (User account : farmerUsers) {
            Farmer profile = farmerProfiles.get(account.getId());
            List<Orchard> own = orchardList.stream().filter(o -> o.getKey().getFarmerId().equals(account.getId())).toList();
            profile.setOrchardCount(own.size());
            profile.setOliveTreeCount(own.stream().mapToInt(Orchard::getOliveTreeCount).sum());
            profile.setTotalAreaHectares(own.stream().map(Orchard::getArea).reduce(BigDecimal.ZERO, BigDecimal::add));
            profile.setOliveVarieties(String.join(", ", own.stream()
                    .flatMap(o -> List.of(o.getOliveVarieties().split(",\\s*")).stream()).distinct().toList()));
            farmers.save(profile);
        }

        // 3. Invitation en attente (users + invitation_tokens) et demandes d'inscription
        User invited = invitedUser("rania.zouari@oliveconnect.test", "Rania Zouari", Role.TEAM_LEADER);
        InvitationToken invitation = new InvitationToken();
        invitation.setTokenHash(sha256(DEMO_INVITATION_TOKEN));
        invitation.setUserId(invited.getId());
        invitation.setExpiresAt(now.plus(Duration.ofDays(7)));
        invitation.setUsed(false);
        invitations.save(invitation);

        registration("hedi.bouzid@oliveconnect.test", "Hédi", "Bouzid", "+216 50 214 377", RegistrationRequestStatus.PENDING,
                "Ferme Bouzid", "Sfax", "Thyna", "Route de l'aéroport, Thyna", "6.0", 2, "Chemlali", 540, 2);
        registration("amira.hammami@oliveconnect.test", "Amira", "Hammami", "+216 93 660 128", RegistrationRequestStatus.PENDING,
                "Oliveraie Hammami", "Monastir", "Jemmal", "Zone rurale Jemmal", "3.5", 1, "Chetoui", 310, 1);
        registration("mohamed.benali@oliveconnect.test", "Mohamed", "Ben Ali", "+216 98 112 334", RegistrationRequestStatus.APPROVED,
                "Domaine Ben Ali", "Sfax", "Sakiet Ezzit", "Route de Tunis km 9, Sakiet Ezzit", "13.7", 2, "Chemlali, Zalmati", 1370, 60);
        registration("walid.khemiri@oliveconnect.test", "Walid", "Khemiri", "+216 21 905 442", RegistrationRequestStatus.REJECTED,
                "Ferme Khemiri", "Kairouan", "Haffouz", "Douar El Khemiri", "1.2", 1, "Chemlali", 90, 20);

        // 4. Ressources logistiques (table resources) — les pressoirs viennent de PressoirCatalogInitializer
        Resource tractor1 = tractor("Tracteur 01", "New Holland", "TD5.95", 95, "214 TU 8821", Resource.STATUS_AVAILABLE);
        Resource tractor2 = tractor("Tracteur 02", "Massey Ferguson", "MF 375", 75, "187 TU 4410", Resource.STATUS_AVAILABLE);
        Resource tractor3 = tractor("Tracteur 03", "John Deere", "5075E", 75, "201 TU 3307", Resource.STATUS_AVAILABLE);
        tractor("Tracteur 04", "Kubota", "M7060", 70, "176 TU 9012", Resource.STATUS_MAINTENANCE);
        Resource benne1 = benne("Benne B-01", "Basculante", 6, "RS 104512", Resource.STATUS_AVAILABLE);
        Resource benne2 = benne("Benne B-02", "Basculante", 8, "RS 104587", Resource.STATUS_AVAILABLE);
        Resource benne3 = benne("Benne B-03", "Plateau", 5, "RS 103990", Resource.STATUS_AVAILABLE);
        benne("Benne B-04", "Basculante", 10, "RS 105233", Resource.STATUS_UNAVAILABLE);
        List<Resource> workers = List.of(
                worker("Bechir Mansour", "+216 98 441 220", "Gaulage"),
                worker("Mounir Hadj", "+216 25 330 918", "Conduite tracteur"),
                worker("Sonia Ferjani", "+216 52 118 076", "Ramassage"),
                worker("Khaled Rekik", "+216 97 602 354", "Vibreur"),
                worker("Imen Sassi", "+216 29 874 113", "Ramassage"),
                worker("Tarek Louati", "+216 54 220 687", "Conduite tracteur"));
        equipment("Filets de récolte 8x12 m", EquipmentType.NET, 40, 10, 20);
        equipment("Vibreur de branches portatif", EquipmentType.SHAKER, 6, 2, 45);
        equipment("Filets de récolte 6x10 m", EquipmentType.NET, 8, 10, 60);

        // 5. Pressoirs : fiches mills avec capacité restante du jour
        List<Mill> millList = mills.findAll().stream()
                .filter(Mill::isActive)
                .sorted(Comparator.comparing(Mill::getName))
                .toList();
        if (millList.isEmpty()) {
            throw new IllegalStateException("Aucun pressoir actif : impossible de créer les tournées de démonstration.");
        }
        for (int i = 0; i < millList.size(); i++) {
            Mill mill = millList.get(i);
            mill.setAvailableCapacityKg(Math.round(mill.getDailyCapacityKg() * (0.45 + 0.15 * i)));
            mill.setCapacityUpdatedAt(now);
            mills.save(mill);
        }

        // 6. Demandes de récolte (harvest_requests + harvest_requests_queue + harvest_request_lookup)
        Map<String, Orchard> byName = new HashMap<>();
        orchardList.forEach(o -> byName.put(o.getName(), o));

        HarvestRequest r1 = request(byName.get("Verger Sakiet Nord"), HarvestRequestType.PLANNED, -45, 8, 4200, null, "Première passe sur les rangs nord.");
        HarvestRequest r2 = request(byName.get("Verger El Jem Amphithéâtre"), HarvestRequestType.PLANNED, -44, 7, 6500, null, null);
        HarvestRequest r3 = request(byName.get("Oliveraie Agareb Est"), HarvestRequestType.PLANNED, -28, 8, 5100, null, null);
        HarvestRequest r4 = request(byName.get("Verger Oued Chaabouni"), HarvestRequestType.PLANNED, -27, 9, 2400, null, "Accès par la piste sud.");
        HarvestRequest r5 = request(byName.get("Ferme Bir Ali"), HarvestRequestType.PLANNED, -21, 7, 2900, null, null);
        HarvestRequest r6 = request(byName.get("Verger Msaken Centre"), HarvestRequestType.PLANNED, -20, 8, 3100, null, null);
        HarvestRequest r7 = request(byName.get("Verger Mahrès Littoral"), HarvestRequestType.PLANNED, -15, 8, 3800, null, null);
        HarvestRequest r8 = request(byName.get("Oliveraie Ayadi Sud"), HarvestRequestType.URGENT, -12, 7, 4500, "Olives très mûres, risque de chute après le vent.", null);
        HarvestRequest r9 = request(byName.get("Verger Sakiet Nord"), HarvestRequestType.PLANNED, -14, 9, 3500, null, "Deuxième passe.");
        HarvestRequest r10 = request(byName.get("Verger El Jem Amphithéâtre"), HarvestRequestType.PLANNED, -8, 8, 5800, null, null);
        HarvestRequest r11 = request(byName.get("Oliveraie Agareb Est"), HarvestRequestType.URGENT, -3, 7, 4700, "Attaque de mouche de l'olive constatée.", null);
        HarvestRequest r12 = request(byName.get("Verger Oued Chaabouni"), HarvestRequestType.PLANNED, -2, 9, 2100, null, null);
        HarvestRequest r13 = request(byName.get("Verger Msaken Centre"), HarvestRequestType.PLANNED, -1, 8, 2700, null, null);
        HarvestRequest r14 = request(byName.get("Ferme Bir Ali"), HarvestRequestType.PLANNED, 6, 8, 2600, null, null);
        HarvestRequest r15 = request(byName.get("Verger Mahrès Littoral"), HarvestRequestType.PLANNED, 9, 7, 3300, null, null);
        HarvestRequest r16 = request(byName.get("Jnen El Kallel"), HarvestRequestType.PLANNED, 12, 8, 1500, null, "Chetoui à récolter en vert pour huile fruitée.");
        HarvestRequest r17 = request(byName.get("Oliveraie Ayadi Sud"), HarvestRequestType.URGENT, 2, 7, 3900, "Pluies annoncées, récolte à avancer.", null);
        HarvestRequest r18 = request(byName.get("Verger Sakiet Nord"), HarvestRequestType.PLANNED, 16, 9, 2800, null, null);

        // Statuts sans tournée
        finish(r15, HarvestRequestStatus.APPROVED, null);
        finish(r16, HarvestRequestStatus.PENDING, null);
        finish(r17, HarvestRequestStatus.PENDING, null);
        finish(r18, HarvestRequestStatus.CANCELLED, "Annulée par l'agriculteur : récolte faite en famille.");

        // 7. Tournées (tours + tours_all + tours_by_team_leader) et réceptions (receipts_by_*)
        Mill millA = millList.get(0);
        Mill millB = millList.get(Math.min(1, millList.size() - 1));
        Mill millC = millList.get(Math.min(2, millList.size() - 1));
        List<Resource> crewA = List.of(tractor1, benne1, workers.get(0), workers.get(1), workers.get(2));
        List<Resource> crewB = List.of(tractor2, benne2, workers.get(3), workers.get(4), workers.get(5));
        List<Resource> crewC = List.of(tractor3, benne3, workers.get(1), workers.get(4));

        Tour t1 = tour(-40, leaderHichem, collectionManager, millA, crewA, List.of(r1, r2), TourStatus.COMPLETED, 10350,
                "Bonne récolte, olives saines.");
        receipt(t1, millA, millManager, benne1, 10350, ReceiptQuality.EXCELLENT, 0.4, "Huile extra vierge.");
        Tour t2 = tour(-24, leaderNour, collectionManager, millB, crewB, List.of(r3, r4), TourStatus.COMPLETED, 7120,
                null);
        receipt(t2, millB, millManager, benne2, 7120, ReceiptQuality.GOOD, 0.6, null);
        Tour t3 = tour(-17, leaderHichem, collectionManager, millC, crewC, List.of(r5, r6), TourStatus.COMPLETED, 5640,
                "Retard d'une heure au verger Bir Ali (piste boueuse).");
        receipt(t3, millC, millManager, benne3, 5640, ReceiptQuality.GOOD, 0.7, null);
        Tour t4 = tour(-11, leaderNour, collectionManager, millA, crewB, List.of(r9), TourStatus.CANCELLED, null,
                "Annulée : vent fort (rafales > 60 km/h).");
        finish(r9, HarvestRequestStatus.APPROVED, null);
        Tour t5 = tour(-9, leaderNour, collectionManager, millA, crewA, List.of(r7, r8), TourStatus.COMPLETED, 8460,
                null);
        receipt(t5, millA, millManager, benne1, 8460, ReceiptQuality.AVERAGE, 1.1, "Une partie des olives tombées au sol.");
        Tour t6 = tour(-4, leaderHichem, collectionManager, millB, crewB, List.of(r10), TourStatus.COMPLETED, 5920,
                null);
        receipt(t6, millB, millManager, benne2, 5920, ReceiptQuality.EXCELLENT, 0.3, null);
        Tour t7 = tour(0, leaderHichem, collectionManager, millA, crewA, List.of(r11, r12), TourStatus.IN_PROGRESS, null,
                "Démarrée à 7h15.");
        Tour t8 = tour(3, leaderNour, collectionManager, millC, crewC, List.of(r13, r9), TourStatus.PLANNED, null, null);
        Tour t9 = tour(6, leaderHichem, collectionManager, millB, crewB, List.of(r14), TourStatus.PLANNED, null, null);

        // 8. Diagnostics (diagnoses + image + alertes récentes du verger)
        diagnosis(byName.get("Oliveraie Agareb Est"), "FRUIT", "Mouche de l'olive", 0.91, 3, DiagnosisStatus.DETECTED, -4,
                new Color(73, 94, 36), new Color(58, 36, 20));
        diagnosis(byName.get("Verger Sakiet Nord"), "LEAF", "Oeil de paon", 0.84, 2, DiagnosisStatus.DETECTED, -12,
                new Color(84, 122, 58), new Color(92, 74, 30));
        diagnosis(byName.get("Verger Msaken Centre"), "LEAF", null, null, 0, DiagnosisStatus.NO_DETECTION, -6,
                new Color(96, 138, 70), null);
        diagnosis(byName.get("Ferme Bir Ali"), "BRANCH", "Tuberculose de l'olivier", 0.58, 1, DiagnosisStatus.UNCERTAIN, -2,
                new Color(110, 92, 62), new Color(70, 60, 44));

        // 9. Notifications
        for (HarvestRequest pending : List.of(r16, r17)) {
            notify(collectionManager, pending.getKey().getId(), pending.getCreatedAt(),
                    pending.getRequestType() == HarvestRequestType.URGENT ? "Demande de récolte urgente" : "Nouvelle demande de récolte",
                    pending.getFarmerName() + " a créé une demande pour « " + pending.getOrchardName() + " ».",
                    "HARVEST_REQUEST_CREATED", false);
        }
        for (Tour done : List.of(t1, t2, t3, t5, t6)) {
            notify(collectionManager, done.getId(), done.getScheduledDate().plus(Duration.ofHours(9)), "Réception au pressoir",
                    "La tournée du chef d'équipe " + done.getTeamLeaderName() + " a été réceptionnée : "
                            + done.getHarvestedQuantityKg() + " kg.", "TOUR_RECEIVED", true);
        }
        notify(collectionManager, t7.getId(), now.minus(Duration.ofHours(1)), "Incident terrain",
                "Crevaison sur la benne B-01, intervention en cours (30 min).", "FIELD_INCIDENT", false);
        notify(leaderHichem, t7.getId(), now.minus(Duration.ofHours(1)), "Incident signalé",
                "Votre signalement a été transmis au responsable de collecte.", "FIELD_INCIDENT_SENT", true);
        notify(leaderHichem, t9.getId(), t9.getCreatedAt(), "Tournée assignée",
                "Une tournée vous est assignée vers " + t9.getPressoirName() + ".", "TOUR_ASSIGNED", false);
        notify(leaderNour, t8.getId(), t8.getCreatedAt(), "Tournée assignée",
                "Une tournée vous est assignée vers " + t8.getPressoirName() + ".", "TOUR_ASSIGNED", false);
        for (Tour planned : List.of(t8, t9)) {
            for (TourStop stop : planned.getStops()) {
                HarvestRequest row = List.of(r9, r13, r14).stream()
                        .filter(r -> r.getKey().getId().equals(stop.getRequestId())).findFirst().orElseThrow();
                notify(row.getKey().getFarmerId(), row.getKey().getId(), planned.getCreatedAt(), "Collecte planifiée",
                        "Collecte planifiée le " + planned.getScheduledDate().atZone(TUNIS).toLocalDate()
                                + " pour votre verger " + stop.getOrchardName() + ". Modifiable/annulable avant le démarrage.",
                        "TOUR_PLANNED", false);
            }
        }
        notify(logisticsManager, t9.getId(), t9.getCreatedAt(), "Nouvelle tournée planifiée",
                "Nouvelle tournée planifiée le " + t9.getScheduledDate().atZone(TUNIS).toLocalDate()
                        + " mobilisant " + t9.getAssignedResources().size() + " ressource(s).",
                "TOUR_PLANNED_LOGISTICS", false);
        notify(admin, null, now.minus(Duration.ofDays(2)), "Nouvelles demandes d'inscription",
                "2 demandes d'inscription agriculteur sont en attente de validation.", "REGISTRATION_REQUEST", false);

        log.info("Données de démonstration insérées. Comptes : *@oliveconnect.test / mot de passe {}", DEMO_PASSWORD);

        // 10. Météo (weather_data, weather_alerts, agricultural_recommendations) via Open-Meteo
        try {
            weather.refreshStaleForecasts();
        } catch (RuntimeException ex) {
            log.warn("Météo de démonstration non récupérée (sera réessayée par le scheduler) : {}", ex.getMessage());
        }
    }

    // ------------------------------------------------------------------ comptes

    private record FarmerSeed(String email, String firstName, String lastName, String phone,
                              AgriculturalStatus status, String farmName, String governorate,
                              String delegation, String address) {}

    private record OrchardSeed(int farmerIndex, String name, String governorate, String delegation,
                               double latitude, double longitude, String area, String varieties, int trees,
                               OrchardStatus status, MaturityStatus maturity) {}

    private User user(String email, String fullName, Role role, String passwordHash, int daysAgo) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setFullName(fullName);
        user.setRole(role.name());
        user.setPasswordHash(passwordHash);
        user.setEnabled(true);
        user.setCreatedAt(now.minus(Duration.ofDays(daysAgo)));
        users.save(user);
        usersByEmail.save(new UserByEmail(email, user.getId()));
        return user;
    }

    private User invitedUser(String email, String fullName, Role role) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setFullName(fullName);
        user.setRole(role.name());
        user.setEnabled(false);
        user.setCreatedAt(now.minus(Duration.ofDays(1)));
        users.save(user);
        usersByEmail.save(new UserByEmail(email, user.getId()));
        return user;
    }

    private Farmer farmer(User account, FarmerSeed seed) {
        Farmer farmer = new Farmer();
        farmer.setUserId(account.getId());
        farmer.setFirstName(seed.firstName());
        farmer.setLastName(seed.lastName());
        farmer.setPhone(seed.phone());
        farmer.setAgriculturalStatus(seed.status());
        farmer.setFarmName(seed.farmName());
        farmer.setGovernorate(seed.governorate());
        farmer.setDelegation(seed.delegation());
        farmer.setFarmAddress(seed.address());
        farmer.setUpdatedAt(now);
        return farmer;
    }

    private Orchard orchard(User owner, OrchardSeed seed) {
        Orchard orchard = new Orchard();
        orchard.setKey(new OrchardKey(owner.getId(), UUID.randomUUID()));
        orchard.setName(seed.name());
        orchard.setGovernorate(seed.governorate());
        orchard.setDelegation(seed.delegation());
        orchard.setAddress(seed.delegation() + ", " + seed.governorate());
        orchard.setLatitude(seed.latitude());
        orchard.setLongitude(seed.longitude());
        orchard.setArea(new BigDecimal(seed.area()));
        orchard.setOliveVarieties(seed.varieties());
        orchard.setOliveVarietyName(seed.varieties());
        orchard.setOliveTreeCount(seed.trees());
        orchard.setOrchardStatus(seed.status());
        orchard.setMaturityStatus(seed.maturity());
        orchard.setFarmerName(owner.getFullName());
        orchard.setCreatedAt(now.minus(Duration.ofDays(75)));
        orchard.setUpdatedAt(now);
        orchard.setRecentAlerts(new ArrayList<>());
        return orchards.save(orchard);
    }

    private void registration(String email, String firstName, String lastName, String phone,
                              RegistrationRequestStatus status, String farmName, String governorate,
                              String delegation, String address, String area, int orchardCount,
                              String varieties, int trees, int daysAgo) {
        RegistrationRequest request = new RegistrationRequest();
        request.setEmail(email);
        request.setFullName(firstName + " " + lastName);
        request.setFirstName(firstName);
        request.setLastName(lastName);
        request.setPhone(phone);
        request.setStatus(status);
        request.setRequestedAt(now.minus(Duration.ofDays(daysAgo)));
        request.setAgriculturalStatus(AgriculturalStatus.OWNER);
        request.setFarmName(farmName);
        request.setGovernorate(governorate);
        request.setDelegation(delegation);
        request.setFarmAddress(address);
        request.setTotalAreaHectares(new BigDecimal(area));
        request.setOrchardCount(orchardCount);
        request.setOliveVarieties(varieties);
        request.setOliveTreeCount(trees);
        registrations.save(request);
    }

    // ------------------------------------------------------------------ ressources

    private Resource tractor(String name, String brand, String model, int powerHp, String registration, String status) {
        Resource tractor = newResource(ResourceCategory.TRACTOR, name, status);
        tractor.putAttribute(BRAND, brand);
        tractor.putAttribute(MODEL, model);
        tractor.putAttribute(POWER_HP, powerHp);
        tractor.putAttribute(REGISTRATION_NUMBER, registration);
        return resources.create(tractor);
    }

    private Resource benne(String name, String type, int capacityTons, String registration, String status) {
        Resource benne = newResource(ResourceCategory.BENNE, name, status);
        benne.putAttribute(BENNE_TYPE, type);
        benne.putAttribute(CAPACITY_TONS, capacityTons);
        benne.putAttribute(REGISTRATION_NUMBER, registration);
        return resources.create(benne);
    }

    private Resource worker(String name, String phone, String specialty) {
        Resource worker = newResource(ResourceCategory.WORKER, name, Resource.STATUS_AVAILABLE);
        worker.putAttribute(PHONE, phone);
        worker.putAttribute(SPECIALTY, specialty);
        return resources.create(worker);
    }

    private void equipment(String name, EquipmentType type, int quantity, int lowStockThreshold, int restockedDaysAgo) {
        Resource equipment = newResource(ResourceCategory.EQUIPMENT, name, Resource.STATUS_AVAILABLE);
        equipment.putAttribute(EQUIPMENT_TYPE, type.name());
        equipment.putAttribute(QUANTITY, quantity);
        equipment.putAttribute(LOW_STOCK_THRESHOLD, lowStockThreshold);
        equipment.putAttribute(LAST_RESTOCKED_AT, now.minus(Duration.ofDays(restockedDaysAgo)));
        resources.create(equipment);
    }

    private Resource newResource(ResourceCategory category, String name, String status) {
        Resource resource = new Resource(category, UUID.randomUUID());
        resource.setNameOrMatricule(name);
        resource.setStatus(status);
        resource.setCreatedAt(now.minus(Duration.ofDays(90)));
        return resource;
    }

    // ------------------------------------------------------------------ demandes et tournées

    private HarvestRequest request(Orchard orchard, HarvestRequestType type, int dayOffset, int hour,
                                   int quantityKg, String urgencyReason, String notes) {
        LocalDate preferred = today.plusDays(dayOffset);
        Instant createdAt = preferred.minusDays(type == HarvestRequestType.URGENT ? 1 : 6)
                .atTime(10, 30).atZone(TUNIS).toInstant();
        if (createdAt.isAfter(now)) createdAt = now.minus(Duration.ofHours(3));
        HarvestRequest request = new HarvestRequest();
        request.setKey(new HarvestRequestKey(orchard.getKey().getFarmerId(), UUID.randomUUID()));
        request.setOrchardId(orchard.getKey().getId());
        request.setRequestType(type);
        request.setStatus(HarvestRequestStatus.APPROVED);
        request.setPreferredDate(preferred);
        request.setPreferredHour(hour);
        request.setEstimatedQuantityKg(quantityKg);
        request.setNotes(notes);
        request.setUrgencyReason(urgencyReason);
        request.setFarmerName(orchard.getFarmerName());
        request.setOrchardName(orchard.getName());
        request.setOliveVarietyName(orchard.getOliveVarietyName());
        request.setLatitude(orchard.getLatitude());
        request.setLongitude(orchard.getLongitude());
        request.setCreatedAt(createdAt);
        request.setUpdatedAt(createdAt);
        lookups.save(new HarvestRequestLookup(request.getKey().getId(), request.getKey().getFarmerId()));
        return request;
    }

    private void finish(HarvestRequest request, HarvestRequestStatus status, String rejectionReason) {
        request.setStatus(status);
        request.setRejectionReason(rejectionReason);
        if (status != HarvestRequestStatus.SCHEDULED && status != HarvestRequestStatus.COMPLETED) {
            request.setTourId(null);
            request.setScheduledDate(null);
            request.setTourStatus(null);
        }
        request.setUpdatedAt(now.isBefore(request.getCreatedAt()) ? request.getCreatedAt() : now);
        harvestRequests.saveAndIndex(request);
    }

    private Tour tour(int dayOffset, User leader, User manager, Mill mill, List<Resource> crew,
                      List<HarvestRequest> requests, TourStatus status, Integer harvestedKg, String notes) {
        Instant scheduled = today.plusDays(dayOffset).atTime(7, 0).atZone(TUNIS).toInstant();
        Instant createdAt = scheduled.minus(Duration.ofDays(3));
        if (createdAt.isAfter(now)) createdAt = now.minus(Duration.ofHours(2));

        Tour tour = new Tour();
        tour.setId(UUID.randomUUID());
        tour.setScheduledDate(scheduled);
        tour.setStatus(status);
        tour.setTeamLeaderId(leader.getId());
        tour.setTeamLeaderName(leader.getFullName());
        tour.setCreatedByManagerId(manager.getId());
        tour.setPressoirId(mill.getId());
        tour.setPressoirName(mill.getName());
        tour.setHarvestedQuantityKg(harvestedKg);
        tour.setNotes(notes);
        tour.setCreatedAt(createdAt);
        tour.setUpdatedAt(status == TourStatus.PLANNED ? createdAt : scheduled.plus(Duration.ofHours(8)).isAfter(now) ? now : scheduled.plus(Duration.ofHours(8)));

        List<ResourceSnapshot> snapshots = new ArrayList<>();
        for (Resource resource : crew) {
            snapshots.add(new ResourceSnapshot(resource.resourceId(), resource.getNameOrMatricule(), resource.category()));
        }
        tour.setAssignedResources(snapshots);
        tour.setResourcesSummary(String.join(", ", crew.stream().map(Resource::getNameOrMatricule).toList()));

        HarvestRequestStatus stopStatus = switch (status) {
            case COMPLETED -> HarvestRequestStatus.COMPLETED;
            case CANCELLED -> HarvestRequestStatus.APPROVED;
            default -> HarvestRequestStatus.SCHEDULED;
        };
        int totalEstimated = requests.stream().mapToInt(HarvestRequest::getEstimatedQuantityKg).sum();
        List<TourStop> stops = new ArrayList<>();
        int order = 1;
        for (HarvestRequest request : requests) {
            Double harvested = null;
            if (harvestedKg != null && totalEstimated > 0) {
                harvested = (double) Math.round(harvestedKg * (double) request.getEstimatedQuantityKg() / totalEstimated);
            } else if (status == TourStatus.IN_PROGRESS && order == 1) {
                harvested = (double) Math.round(request.getEstimatedQuantityKg() * 0.95);
            }
            TourStatus requestTourStatus = status == TourStatus.CANCELLED ? null : status;
            stops.add(TourStop.builder()
                    .requestId(request.getKey().getId())
                    .orchardId(request.getOrchardId())
                    .orchardName(request.getOrchardName())
                    .farmerName(request.getFarmerName())
                    .latitude(request.getLatitude())
                    .longitude(request.getLongitude())
                    .estimatedQuantity(request.getEstimatedQuantityKg().doubleValue())
                    .harvestedQuantity(harvested)
                    .status(status == TourStatus.IN_PROGRESS && order == 1 ? HarvestRequestStatus.COMPLETED : stopStatus)
                    .stopOrder(order++)
                    .build());
            if (status != TourStatus.CANCELLED) {
                request.setStatus(status == TourStatus.COMPLETED ? HarvestRequestStatus.COMPLETED : HarvestRequestStatus.SCHEDULED);
                request.setTourId(tour.getId());
                request.setScheduledDate(scheduled);
                request.setTourStatus(requestTourStatus);
                request.setUpdatedAt(tour.getUpdatedAt());
                harvestRequests.saveAndIndex(request);
            }
        }
        tour.setStops(stops);
        return tours.save(tour, null);
    }

    private void receipt(Tour tour, Mill mill, User receivedBy, Resource benne, double weightKg,
                         ReceiptQuality quality, Double acidity, String notes) {
        Instant receivedAt = tour.getScheduledDate().plus(Duration.ofHours(9));
        UUID receiptId = UUID.randomUUID();

        ReceiptByMillDay byDay = new ReceiptByMillDay();
        byDay.setKey(new ReceiptByMillDayKey(mill.getId(), receivedAt.atZone(TUNIS).toLocalDate(), receivedAt, receiptId));
        byDay.setTourId(tour.getId());
        byDay.setBenneReference(benne.getNameOrMatricule());
        byDay.setWeightKg(weightKg);
        byDay.setQuality(quality);
        byDay.setAcidityPercent(acidity);
        byDay.setNotes(notes);
        byDay.setReceivedBy(receivedBy.getId());
        receiptsByMillDay.save(byDay);

        ReceiptByTour byTour = new ReceiptByTour();
        byTour.setKey(new ReceiptByTourKey(tour.getId(), receivedAt, receiptId));
        byTour.setMillId(mill.getId());
        byTour.setBenneReference(benne.getNameOrMatricule());
        byTour.setWeightKg(weightKg);
        byTour.setQuality(quality);
        byTour.setAcidityPercent(acidity);
        byTour.setNotes(notes);
        byTour.setReceivedBy(receivedBy.getId());
        receiptsByTour.save(byTour);
    }

    // ------------------------------------------------------------------ diagnostics et notifications

    private void diagnosis(Orchard orchard, String imageType, String disease, Double confidence, int detections,
                           DiagnosisStatus status, int dayOffset, Color base, Color spots) {
        int width = 640;
        int height = 480;
        String imageKey = writeImage(width, height, base, spots, detections);
        Instant createdAt = today.plusDays(dayOffset).atTime(11, 0).atZone(TUNIS).toInstant();

        StringBuilder predictions = new StringBuilder("[");
        for (int i = 0; i < detections; i++) {
            if (i > 0) predictions.append(',');
            double c = Math.max(0.3, confidence - 0.07 * i);
            predictions.append(String.format(java.util.Locale.ROOT,
                    "{\"diseaseName\":\"%s\",\"confidence\":%.2f,\"x\":%d,\"y\":%d,\"width\":%d,\"height\":%d}",
                    disease, c, 160 + 140 * i, 180 + 40 * i, 90, 80));
        }
        predictions.append(']');

        Diagnosis diagnosis = new Diagnosis();
        diagnosis.setKey(new DiagnosisKey(orchard.getKey().getFarmerId(), UUID.randomUUID()));
        diagnosis.setOrchardId(orchard.getKey().getId());
        diagnosis.setOrchardName(orchard.getName());
        diagnosis.setImageType(imageType);
        diagnosis.setImageKey(imageKey);
        diagnosis.setDiseaseName(disease);
        diagnosis.setConfidence(confidence);
        diagnosis.setDetectionCount(detections);
        diagnosis.setImageWidth(width);
        diagnosis.setImageHeight(height);
        diagnosis.setStatus(status.name());
        diagnosis.setPredictionsJson(predictions.toString());
        diagnosis.setCreatedAt(createdAt);
        diagnoses.save(diagnosis);

        String description = switch (status) {
            case DETECTED -> disease + " détectée (confiance " + Math.round(confidence * 100) + " %).";
            case UNCERTAIN -> "Résultat incertain : " + disease + " possible, à confirmer par un technicien.";
            case NO_DETECTION -> "Aucune maladie détectée.";
        };
        List<AlertSummary> alerts = new ArrayList<>();
        alerts.add(new AlertSummary(diagnosis.getKey().getId(), disease != null ? disease : status.name(),
                description, createdAt, status));
        if (orchard.getRecentAlerts() != null) alerts.addAll(orchard.getRecentAlerts());
        orchard.setRecentAlerts(alerts.size() > 5 ? alerts.subList(0, 5) : alerts);
        orchards.save(orchard);
    }

    /** Génère une image PNG simple (feuillage + taches) pour que le diagnostic soit affichable. */
    private String writeImage(int width, int height, Color base, Color spots, int spotCount) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(232, 228, 210));
        g.fillRect(0, 0, width, height);
        g.setColor(base);
        g.fillOval(60, 120, 520, 240);
        g.setColor(base.darker());
        g.drawLine(80, 240, 560, 240);
        if (spots != null) {
            g.setColor(spots);
            for (int i = 0; i < Math.max(1, spotCount); i++) {
                g.fillOval(180 + 140 * i, 195 + 40 * i, 50, 45);
            }
        }
        g.dispose();
        String key = UUID.randomUUID() + ".png";
        try {
            Files.createDirectories(diagnosisImageDirectory);
            ImageIO.write(image, "png", diagnosisImageDirectory.resolve(key).toFile());
        } catch (IOException ex) {
            log.warn("Image de diagnostic de démonstration non écrite : {}", ex.getMessage());
        }
        return key;
    }

    private void notify(User user, UUID referenceId, Instant createdAt, String title, String message, String type, boolean read) {
        notify(user.getId(), referenceId, createdAt, title, message, type, read);
    }

    private void notify(UUID userId, UUID referenceId, Instant createdAt, String title, String message, String type, boolean read) {
        Notification notification = new Notification();
        notification.setKey(new NotificationKey(userId, createdAt, UUID.randomUUID()));
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setType(type);
        notification.setReferenceId(referenceId);
        notification.setRead(read);
        notifications.save(notification);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponible", ex);
        }
    }
}
