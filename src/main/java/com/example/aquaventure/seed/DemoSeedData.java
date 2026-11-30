package com.example.aquaventure.seed;

import java.util.List;

import com.example.aquaventure.entity.EquipmentType;
import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.SchoolCategory;
import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.WaveType;

/** Static catalogue of realistic Sri Lankan surf demo data used by {@link DemoDataSeeder}. */
final class DemoSeedData {

    private DemoSeedData() {
    }

    static final String EAST = "Eastern Province";
    static final String SOUTH = "Southern Province";
    static final String WEST = "Western Province";
    static final String NORTH_WEST = "North Western Province";
    static final String EAST_SEASON = "April – October";
    static final String SOUTH_SEASON = "November – April";

    record Spot(String slug, String name, String region, String area, double lat, double lng, WaveType waveType,
                String season, List<SkillLevel> levels, boolean active, String description) {
    }

    static final List<Spot> SPOTS = List.of(
            new Spot("arugam-bay", "Arugam Bay", EAST, "Arugam Bay (Main Point)", 6.8389, 81.8364, WaveType.POINT_BREAK,
                    EAST_SEASON, List.of(SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED), true,
                    "Sri Lanka's most famous wave: a long, peeling right-hand point break that draws surfers from around the world from April to October."),
            new Spot("whisky-point", "Whisky Point", EAST, "Pottuvil North", 6.9120, 81.8425, WaveType.POINT_BREAK,
                    EAST_SEASON, List.of(SkillLevel.BEGINNER, SkillLevel.INTERMEDIATE), true,
                    "A mellow, sandy-bottom right-hander north of Pottuvil. Friendly, forgiving waves make it a favourite for learners and longboarders."),
            new Spot("peanut-farm", "Peanut Farm", EAST, "Panama Road", 6.8015, 81.8190, WaveType.POINT_BREAK,
                    EAST_SEASON, List.of(SkillLevel.BEGINNER, SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED), true,
                    "Two right-hand breaks off a palm-fringed beach south of Arugam Bay – a gentle inside section for beginners and a punchier outside peak."),
            new Spot("pottuvil-point", "Pottuvil Point", EAST, "Pottuvil", 6.8860, 81.8370, WaveType.POINT_BREAK,
                    EAST_SEASON, List.of(SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED), true,
                    "A long sand-bottom right that can run for hundreds of metres on a good swell, set against dunes and boulders."),
            new Spot("elephant-rock", "Elephant Rock", EAST, "Arugam Bay South", 6.8235, 81.8300, WaveType.REEF_BREAK,
                    EAST_SEASON, List.of(SkillLevel.INTERMEDIATE), true,
                    "A sheltered right-hander in a quiet cove beneath the rock that gives the spot its name; best on bigger swells."),
            new Spot("okanda", "Okanda", EAST, "Kumana", 6.6570, 81.7710, WaveType.POINT_BREAK,
                    EAST_SEASON, List.of(SkillLevel.ADVANCED), true,
                    "A remote right-hand point at the edge of Kumana National Park – uncrowded, wild and best for experienced surfers."),
            new Spot("lighthouse-point", "Lighthouse Point", EAST, "Arugam Bay", 6.8455, 81.8392, WaveType.REEF_BREAK,
                    EAST_SEASON, List.of(SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED), true,
                    "A fast reef-break right north of the main point that wakes up on mid-size swells and an incoming tide."),
            new Spot("pasikudah", "Pasikudah", EAST, "Kalkudah", 7.9282, 81.5610, WaveType.BEACH_BREAK,
                    EAST_SEASON, List.of(SkillLevel.BEGINNER), true,
                    "A shallow, reef-protected bay with small, gentle waves – a calm place for first-timers and kids."),
            new Spot("weligama", "Weligama", SOUTH, "Weligama Bay", 5.9726, 80.4296, WaveType.BEACH_BREAK,
                    SOUTH_SEASON, List.of(SkillLevel.BEGINNER, SkillLevel.INTERMEDIATE), true,
                    "A wide sandy bay with soft, rolling waves – the best place on the south coast to learn to surf."),
            new Spot("mirissa", "Mirissa", SOUTH, "Mirissa Beach", 5.9447, 80.4590, WaveType.REEF_BREAK,
                    SOUTH_SEASON, List.of(SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED), true,
                    "A short, fun reef break at the western end of Mirissa beach with a lively surf and café scene."),
            new Spot("hikkaduwa", "Hikkaduwa", SOUTH, "Hikkaduwa Main Reef", 6.1395, 80.0995, WaveType.REEF_BREAK,
                    SOUTH_SEASON, List.of(SkillLevel.BEGINNER, SkillLevel.INTERMEDIATE, SkillLevel.ADVANCED), true,
                    "Several reef peaks along a busy beach town; the main reef offers lefts and rights for every level."),
            new Spot("mount-lavinia", "Mount Lavinia", WEST, "Dehiwala-Mount Lavinia", 6.8389, 79.8636, WaveType.BEACH_BREAK,
                    SOUTH_SEASON, List.of(SkillLevel.BEGINNER), false,
                    "A city beach break south of Colombo. Currently closed to lessons while the beach is being restored."),
            new Spot("kalpitiya", "Kalpitiya", NORTH_WEST, "Kalpitiya Lagoon", 8.2310, 79.7610, WaveType.BEACH_BREAK,
                    "May – September", List.of(SkillLevel.INTERMEDIATE), false,
                    "Better known for kitesurfing; surf lessons are paused here until a local partner is approved."));

    record School(String slug, String name, String emailUser, SchoolStatus status, SchoolCategory category,
                  String spotSlug, String contactPerson, String phone, String address, String open, String close,
                  boolean socials, String statusReason, int[] lessonKinds, int instructorCount, String description) {
    }

    // lesson kinds: 0 beginner group, 1 private, 2 intermediate, 3 advanced, 4 kids, 5 training, 6 camp
    static final List<School> SCHOOLS = List.of(
            new School("arugam-bay-surf-school", "Arugam Bay Surf School", "arugambay", SchoolStatus.APPROVED,
                    SchoolCategory.SURF_SCHOOL, "arugam-bay", "Nuwan Perera", "+94 77 123 4567", "Main Street, Arugam Bay, Pottuvil",
                    "06:00", "18:00", true, null, new int[]{0, 1, 2, 3, 6}, 6,
                    "Family-run surf school on the main point since 2012. ISA-certified local coaches, small groups and free boards for students."),
            new School("surf-vibes-school", "Surf Vibes School", "surfvibes", SchoolStatus.APPROVED,
                    SchoolCategory.SURF_SCHOOL, "whisky-point", "Kasun Jayasuriya", "+94 76 234 5678", "Whisky Point Road, Pottuvil",
                    "06:00", "17:30", true, null, new int[]{0, 1, 4, 5}, 5,
                    "Laid-back surf school at Whisky Point focusing on first waves and longboarding, with kids sessions every weekend."),
            new School("bluewave-surf-school", "BlueWave Surf School", "bluewave", SchoolStatus.APPROVED,
                    SchoolCategory.SURF_SCHOOL, "arugam-bay", "Ruwan Fernando", "+94 71 345 6789", "Beach Road, Arugam Bay",
                    "05:30", "18:00", true, null, new int[]{0, 1, 2, 5}, 5,
                    "Progression-focused coaching with video analysis after every session. Beginner to intermediate specialists."),
            new School("whisky-point-surf-co", "Whisky Point Surf Co", "whiskypoint", SchoolStatus.APPROVED,
                    SchoolCategory.SURF_SCHOOL, "whisky-point", "Tharindu Silva", "+94 75 456 7890", "Ullai, Whisky Point",
                    "06:00", "18:00", false, null, new int[]{0, 1, 2, 4}, 4,
                    "Small beachfront surf shop and school right in front of the Whisky Point peak."),
            new School("peanut-farm-surf-camp", "Peanut Farm Surf Camp", "peanutfarm", SchoolStatus.APPROVED,
                    SchoolCategory.SURF_CAMP, "peanut-farm", "Mohamed Rizwan", "+94 77 567 8901", "Panama Road, Peanut Farm, Pottuvil",
                    "06:00", "18:30", true, null, new int[]{0, 2, 3, 6, 5}, 5,
                    "All-inclusive surf camp among the palms: daily coaching, yoga, transport to the best spots and three-day camps."),
            new School("weligama-surf-academy", "Weligama Surf Academy", "weligama", SchoolStatus.APPROVED,
                    SchoolCategory.SURF_SCHOOL, "weligama", "Dilshan Kumara", "+94 70 678 9012", "Matara Road, Weligama",
                    "06:30", "18:00", true, null, new int[]{0, 1, 4, 5, 2, 6}, 6,
                    "The south coast's largest academy on the gentle waves of Weligama Bay – the perfect place to stand up for the first time."),
            new School("mirissa-surf-club", "Mirissa Surf Club", "mirissa", SchoolStatus.APPROVED,
                    SchoolCategory.SURF_SCHOOL, "mirissa", "Sanjeewa Bandara", "+94 72 789 0123", "Beach Road, Mirissa",
                    "06:00", "17:00", true, null, new int[]{1, 2, 3, 5}, 4,
                    "Reef-break coaching for surfers who can already catch green waves, plus private lessons for all levels."),
            new School("hikkaduwa-wave-riders", "Hikkaduwa Wave Riders", "hikkaduwa", SchoolStatus.APPROVED,
                    SchoolCategory.SURF_SCHOOL, "hikkaduwa", "Chaminda Rathnayake", "+94 77 890 1234", "Galle Road, Hikkaduwa",
                    "06:00", "18:00", false, null, new int[]{0, 1, 2, 4, 3}, 5,
                    "Hikkaduwa's friendly surf crew, teaching on the main reef and the beginner-friendly beach break."),
            new School("east-coast-surf-academy", "East Coast Surf Academy", "eastcoast", SchoolStatus.PENDING,
                    SchoolCategory.SURF_SCHOOL, "pottuvil-point", "Suresh Tharmalingam", "+94 76 901 2345", "Pottuvil Town",
                    "06:00", "18:00", true, null, new int[]{}, 0,
                    "New surf academy in Pottuvil offering beginner courses and surf guiding along the east coast."),
            new School("pottuvil-surf-lodge", "Pottuvil Surf Lodge", "pottuvillodge", SchoolStatus.PENDING,
                    SchoolCategory.SURF_CAMP, "elephant-rock", "Ishara Madushan", "+94 71 012 3456", "Lagoon Road, Pottuvil",
                    "07:00", "19:00", false, null, new int[]{}, 0,
                    "Boutique surf lodge with daily lessons, board rental and lagoon safaris."),
            new School("surf-lanka-tours", "Surf Lanka Tours", "surflanka", SchoolStatus.REJECTED,
                    SchoolCategory.TOUR_OPERATOR, "hikkaduwa", "Pradeep Wickramasinghe", "+94 75 123 9876", "Colombo Road, Hikkaduwa",
                    "08:00", "17:00", true,
                    "The business registration certificate was missing and no instructor certifications were provided.",
                    new int[]{}, 0, "Surf tours around the island with transport and accommodation packages."),
            new School("ocean-breeze-surf-camp", "Ocean Breeze Surf Camp", "oceanbreeze", SchoolStatus.SUSPENDED,
                    SchoolCategory.SURF_CAMP, "pasikudah", "Kavindu Herath", "+94 70 456 1237", "Kalkudah Road, Pasikudah",
                    "06:30", "18:00", true,
                    "Suspended after repeated safety complaints about missing lifeguard cover during kids sessions.",
                    new int[]{0, 4}, 3, "Beach camp on the calm waters of Pasikudah with family surf packages."));

    record LessonKind(String code, String title, LessonType type, SkillLevel level, int minutes, int price, int max,
                      String image, String description) {
    }

    static final List<LessonKind> LESSON_KINDS = List.of(
            new LessonKind("BG", "Beginner Group Lesson", LessonType.GROUP, SkillLevel.BEGINNER, 120, 5000, 8, "beginner-group",
                    "Your first waves: safety, paddling and pop-up on the sand, then white-water waves with an instructor beside you."),
            new LessonKind("PR", "Private Surf Lesson", LessonType.PRIVATE, SkillLevel.INTERMEDIATE, 90, 10000, 1, "private-lesson",
                    "One-to-one coaching tailored to your level, with feedback on every wave."),
            new LessonKind("IN", "Intermediate Surf Lesson", LessonType.GROUP, SkillLevel.INTERMEDIATE, 120, 6500, 6, "intermediate",
                    "For surfers catching green waves: wave selection, trimming, bottom turns and line-up etiquette."),
            new LessonKind("AD", "Advanced Surf Coaching", LessonType.SEMI_PRIVATE, SkillLevel.ADVANCED, 120, 14000, 3, "advanced-coaching",
                    "Performance coaching on the outside peaks with video analysis of your manoeuvres."),
            new LessonKind("KI", "Kids Surf Session", LessonType.KIDS, SkillLevel.BEGINNER, 90, 4000, 6, "kids-session",
                    "Fun, safe sessions for 6–14 year olds in small waves, with two instructors in the water."),
            new LessonKind("TR", "Surf Training Session", LessonType.GROUP, SkillLevel.ALL_LEVELS, 120, 6000, 8, "training-session",
                    "Mixed-level training: fitness, paddling technique and supervised free surf."),
            new LessonKind("SC", "3-Day Surf Camp", LessonType.SURF_CAMP, SkillLevel.ALL_LEVELS, 540, 38000, 6, "surf-camp",
                    "Three mornings of coaching, theory sessions and a surf trip to a secret spot. Boards and rash guards included."));

    record Gear(String name, EquipmentType type, String image, String condition, String description) {
    }

    static final List<Gear> GEAR = List.of(
            new Gear("Soft-top Surfboard 8'0\"", EquipmentType.SOFTBOARD, "soft-top", "Good", "Stable foam board for beginners."),
            new Gear("Longboard 9'1\"", EquipmentType.SURFBOARD, "longboard", "Excellent", "Classic noserider for small, clean days."),
            new Gear("Shortboard 6'2\"", EquipmentType.SURFBOARD, "shortboard", "Good", "Performance shortboard for advanced surfers."),
            new Gear("Wetsuit 3/2 mm", EquipmentType.WETSUIT, "wetsuit", "Good", "Full suit for early mornings and reef protection."),
            new Gear("Rash Guard (UV 50+)", EquipmentType.RASH_GUARD, "wetsuit", "Excellent", "Long-sleeve sun protection."),
            new Gear("Surfboard Leash 8ft", EquipmentType.LEASH, "leash", "Good", "Coiled leash for boards up to 9 ft."),
            new Gear("Stand-up Paddle Board", EquipmentType.PADDLE, "paddle", "Fair", "Inflatable SUP with paddle for flat days."),
            new Gear("Surf Wax & Comb", EquipmentType.OTHER, "wax", "New", "Tropical-water wax with a base-coat comb."),
            new Gear("Surf Helmet", EquipmentType.SAFETY, "helmet", "Good", "Impact helmet for shallow reef sessions."),
            new Gear("Fin Set (Thruster)", EquipmentType.OTHER, "fins", "Good", "FCS-compatible thruster fins."),
            new Gear("Traction Pad", EquipmentType.OTHER, "traction-pad", "Excellent", "Three-piece tail pad."));

    static final String[] INSTRUCTOR_NAMES = {
            "Nuwan Perera", "Kasun Jayasuriya", "Tharindu Silva", "Ruwan Fernando", "Dilshan Kumara", "Sanjeewa Bandara",
            "Chaminda Rathnayake", "Kavindu Herath", "Mohamed Rizwan", "Suresh Tharmalingam", "Ishara Madushan",
            "Lahiru Gunawardena", "Janaka Dissanayake", "Asanka Wijesinghe", "Roshan Senanayake", "Pradeep Weerasinghe",
            "Ahamed Nizam", "Sivakumar Rajan", "Jake Thompson", "Lena Schmidt", "Lucas Martin", "Sofia Rossi",
            "Mia Johnson", "Noah Williams", "Emma Dubois", "Ben Carter", "Chloe Bernard", "Max Fischer",
            "Hannah Becker", "Oliver Brown", "Isuru Abeysekara", "Malith Jayawardena", "Dinesh Pathirana",
            "Nadeesha Fonseka", "Ravindu Liyanage", "Amila Samarasinghe", "Kumar Selvam", "Tom Wilson",
            "Lisa Meyer", "Ethan Clarke", "Gayan Ranasinghe", "Chathura Karunaratne", "Rifkhan Ismail", "Sarah Lewis"};

    static final String[][] LANGUAGE_SETS = {
            {"English", "Sinhala"}, {"English", "Sinhala", "Tamil"}, {"English", "Tamil"}, {"English", "German"},
            {"English", "French"}, {"English", "Sinhala", "German"}, {"English"}, {"English", "Italian"}};

    static final String[][] CERTIFICATIONS = {
            {"ISA Level 1", "First Aid"}, {"ISA Level 2", "Lifeguard"}, {"ISA Level 1"}, {"Lifeguard", "First Aid"},
            {"ISA Level 2", "First Aid", "Lifeguard"}, {}};

    record Person(String first, String last, String country) {
    }

    static final List<Person> SURFERS = List.of(
            new Person("Amal", "Perera", "Sri Lanka"), new Person("Nimal", "Silva", "Sri Lanka"),
            new Person("Kavisha", "Fernando", "Sri Lanka"), new Person("Sahan", "Jayawardena", "Sri Lanka"),
            new Person("Dilini", "Wickramasinghe", "Sri Lanka"), new Person("Hasini", "Gunasekara", "Sri Lanka"),
            new Person("Ravindu", "Senanayake", "Sri Lanka"), new Person("Tharushi", "Rajapaksha", "Sri Lanka"),
            new Person("Pathum", "Herath", "Sri Lanka"), new Person("Arjun", "Mehta", "India"),
            new Person("Priya", "Sharma", "India"), new Person("Rahul", "Nair", "India"),
            new Person("James", "Wilson", "United Kingdom"), new Person("Charlotte", "Taylor", "United Kingdom"),
            new Person("Harry", "Evans", "United Kingdom"), new Person("Amelia", "Hughes", "United Kingdom"),
            new Person("Lukas", "Muller", "Germany"), new Person("Anna", "Schneider", "Germany"),
            new Person("Felix", "Wagner", "Germany"), new Person("Laura", "Hoffmann", "Germany"),
            new Person("Jack", "Robinson", "Australia"), new Person("Chloe", "Mitchell", "Australia"),
            new Person("Liam", "Walker", "Australia"), new Person("Ruby", "Anderson", "Australia"),
            new Person("Louis", "Moreau", "France"), new Person("Camille", "Laurent", "France"),
            new Person("Hugo", "Lefebvre", "France"), new Person("Ahmed", "Shareef", "Maldives"),
            new Person("Aishath", "Ibrahim", "Maldives"), new Person("Dmitry", "Ivanov", "Russia"),
            new Person("Olga", "Petrova", "Russia"), new Person("Sergei", "Smirnov", "Russia"),
            new Person("Daan", "de Vries", "Netherlands"), new Person("Sanne", "Jansen", "Netherlands"),
            new Person("Marco", "Bianchi", "Italy"), new Person("Giulia", "Romano", "Italy"),
            new Person("Ethan", "Miller", "United States"), new Person("Olivia", "Davis", "United States"),
            new Person("Yuki", "Tanaka", "Japan"), new Person("Mateo", "Garcia", "Spain"));

    static final String[] BIOS = {
            "Chasing waves around the island every weekend.", "Learning to surf on my first trip to Sri Lanka!",
            "Longboard lover. Coffee, sunrise sessions and good vibes.", "Working remotely from the south coast this season.",
            "Back in the water after a few years off – keen to progress.", "Snowboarder trying to become a surfer.",
            "Surf, yoga and curry – the perfect holiday.", "Trying to catch my first green wave this month.",
            "Weekend warrior from Colombo.", "Here for the Arugam Bay season, then off to the Maldives."};

    static final String[] REVIEW_GOOD = {
            "Amazing lesson! The instructor was patient and I stood up on my third wave.",
            "Great coaching and really friendly staff. Boards were in perfect condition.",
            "Best surf school in the area – small group and lots of personal tips.",
            "Loved every minute. Clear safety briefing and fun vibes in the water.",
            "Super professional. The video analysis afterwards helped a lot.",
            "My kids had a blast and the instructors were so careful with them.",
            "Excellent spot selection for the conditions. Will book again!",
            "Learned more in one session than in a week on my own.",
            "Friendly local crew, great waves and a beautiful beach."};

    static final String[] REVIEW_MIXED = {
            "Good instructor but the group was a bit too big for the conditions.",
            "Nice session, though we started 20 minutes late.",
            "Waves were messy that day and the lesson felt a bit rushed.",
            "Okay overall – the board I got had a few dings."};
}
