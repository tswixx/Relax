package travel.rhyme.app.data

import travel.rhyme.app.model.*

data class DestinationOption(
    val city: String,
    val country: String,
    val countryCode: String,
    val flag: String,
    val lat: Double,
    val lng: Double,
    val coverUrl: String
)

object SeedCatalog {

    val popularDestinations = listOf(
        DestinationOption("Rome", "Italy", "IT", "🇮🇹", 41.8902, 12.4922, "https://images.unsplash.com/photo-1552832230-c0197dd311b5?w=800&q=80"),
        DestinationOption("Tokyo", "Japan", "JP", "🇯🇵", 35.6762, 139.6503, "https://images.unsplash.com/photo-1540959733332-eab4deabeeaf?w=800&q=80"),
        DestinationOption("Paris", "France", "FR", "🇫🇷", 48.8566, 2.3522, "https://images.unsplash.com/photo-1502602898657-3e91760cbb34?w=800&q=80"),
        DestinationOption("Barcelona", "Spain", "ES", "🇪🇸", 41.3874, 2.1686, "https://images.unsplash.com/photo-1583422409516-2895a77efded?w=800&q=80"),
        DestinationOption("Bali", "Indonesia", "ID", "🇮🇩", -8.5069, 115.2625, "https://images.unsplash.com/photo-1537996194471-e657df975ab4?w=800&q=80"),
        DestinationOption("London", "United Kingdom", "GB", "🇬🇧", 51.5072, -0.1276, "https://images.unsplash.com/photo-1513635269975-59663e0ac1ad?w=800&q=80"),
        DestinationOption("New York", "United States", "US", "🇺🇸", 40.7128, -74.0060, "https://images.unsplash.com/photo-1496442226666-8d4d0e62e6e9?w=800&q=80"),
        DestinationOption("Kyoto", "Japan", "JP", "🇯🇵", 35.0116, 135.7681, "https://images.unsplash.com/photo-1493976040374-85c8e12f0c0e?w=800&q=80"),
        DestinationOption("Amsterdam", "Netherlands", "NL", "🇳🇱", 52.3676, 4.9041, "https://images.unsplash.com/photo-1534351590666-13e3e96b5017?w=800&q=80"),
        DestinationOption("Bangkok", "Thailand", "TH", "🇹🇭", 13.7563, 100.5018, "https://images.unsplash.com/photo-1508009603885-50cf7c579365?w=800&q=80")
    )

    val defaultCollaborators = listOf(
        Collaborator("c_alex", "Alex Rivera", "AR", 0xFF00A3FF, "Creator"),
        Collaborator("c_jake", "Jake Miller", "JM", 0xFFFF9D00, "Editor"),
        Collaborator("c_maya", "Maya Lin", "ML", 0xFFFF4569, "Editor")
    )

    fun buildInitialState(): PersistedAppState {
        val folders = listOf(
            SpotFolder("folder_europe", "Europe 2026", isExpanded = true),
            SpotFolder("folder_asia", "Asia Food & Culture", isExpanded = true)
        )

        val lists = listOf(
            SpotList(
                id = "list_rome",
                name = "Rome Classics",
                subtitle = "Eternal City landmarks & espresso",
                coverUrl = "https://images.unsplash.com/photo-1552832230-c0197dd311b5?w=600&q=80",
                folderId = "folder_europe",
                collaborators = defaultCollaborators.take(2),
                shareCode = "rome26"
            ),
            SpotList(
                id = "list_paris",
                name = "Paris Fashion Week Spots",
                subtitle = "Saved from @wander_luxe",
                coverUrl = "https://images.unsplash.com/photo-1502602898657-3e91760cbb34?w=600&q=80",
                folderId = "folder_europe",
                collaborators = listOf(defaultCollaborators[0]),
                shareCode = "paris10"
            ),
            SpotList(
                id = "list_tokyo",
                name = "Tokyo Eats",
                subtitle = "Omakase, Kaiseki & late-night ramen",
                coverUrl = "https://images.unsplash.com/photo-1579871494447-9811cf80d66c?w=600&q=80",
                folderId = "folder_asia",
                collaborators = defaultCollaborators,
                shareCode = "tokyoeats"
            ),
            SpotList(
                id = "list_barcelona",
                name = "Barcelona Tapas & Views",
                subtitle = "Gothic Quarter gems & architecture",
                coverUrl = "https://images.unsplash.com/photo-1583422409516-2895a77efded?w=600&q=80",
                folderId = "folder_europe",
                collaborators = listOf(defaultCollaborators[0]),
                shareCode = "bcnspots"
            ),
            SpotList(
                id = "list_bali",
                name = "Bali Slow Escape",
                subtitle = "Cliff sunsets, surf & Canggu cafes",
                coverUrl = "https://images.unsplash.com/photo-1537996194471-e657df975ab4?w=600&q=80",
                folderId = "folder_asia",
                collaborators = listOf(defaultCollaborators[0], defaultCollaborators[2]),
                shareCode = "bali26"
            )
        )

        val spots = listOf(
            // ROME SPOTS (matching CreateTrip.mp4 & ImportNotes.mp4)
            Spot(
                id = "rome_colosseum",
                name = "The Colosseum",
                description = "Iconic ancient Roman amphitheater built in 70–80 AD in the heart of Rome.",
                address = "Piazza del Colosseo, 1, 00184 Roma RM, Italy",
                city = "Rome", country = "Italy", countryCode = "IT", flag = "🇮🇹",
                lat = 41.8902, lng = 12.4922,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.9, reviewCountText = "142k",
                imageUrl = "https://images.unsplash.com/photo-1552832230-c0197dd311b5?w=700&q=80",
                sourceType = SourceType.NOTES,
                sourceTitle = "The 8 most iconic places to visit in Rome",
                defaultDurationMinutes = 150,
                personalNote = "Book underground arena tickets for 9:00 AM slot!",
                listIds = listOf("list_rome")
            ),
            Spot(
                id = "rome_pantheon",
                name = "The Pantheon",
                description = "Exceptionally preserved Roman temple circa 118–125 AD with an unreinforced concrete dome.",
                address = "Piazza della Rotonda, 00186 Roma RM, Italy",
                city = "Rome", country = "Italy", countryCode = "IT", flag = "🇮🇹",
                lat = 41.8986, lng = 12.4769,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.9, reviewCountText = "98k",
                imageUrl = "https://images.unsplash.com/photo-1583265627959-fb7042f5133b?w=700&q=80",
                sourceType = SourceType.INSTAGRAM,
                sourceTitle = "@roma_segreta · Eternal City Walk",
                defaultDurationMinutes = 75,
                listIds = listOf("list_rome")
            ),
            Spot(
                id = "rome_trevi",
                name = "Trevi Fountain",
                description = "Stunning Baroque fountain world-famous for travertine sculptures and coin-tossing tradition.",
                address = "Piazza di Trevi, 00187 Roma RM, Italy",
                city = "Rome", country = "Italy", countryCode = "IT", flag = "🇮🇹",
                lat = 41.9009, lng = 12.4833,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.8, reviewCountText = "115k",
                imageUrl = "https://images.unsplash.com/photo-1525874684015-58379d421a52?w=700&q=80",
                sourceType = SourceType.TIKTOK,
                sourceTitle = "@travelguides · Sunrise in Rome",
                defaultDurationMinutes = 60,
                listIds = listOf("list_rome")
            ),
            Spot(
                id = "rome_forum",
                name = "Roman Forum & Palatine Hill",
                description = "Sprawling ruins of ancient plazas, temples, and imperial palaces overlooking Rome.",
                address = "Via della Salara Vecchia, 5/6, 00186 Roma RM, Italy",
                city = "Rome", country = "Italy", countryCode = "IT", flag = "🇮🇹",
                lat = 41.8925, lng = 12.4853,
                category = SpotCategory.MUSEUM,
                rating = 4.8, reviewCountText = "76k",
                imageUrl = "https://images.unsplash.com/photo-1515542622106-78bda8ba0e5b?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "Ancient Rome Walk",
                defaultDurationMinutes = 120,
                listIds = listOf("list_rome")
            ),
            Spot(
                id = "rome_vatican",
                name = "Vatican Museums",
                description = "World-class papal art collections culminating in Michelangelo's Sistine Chapel ceiling.",
                address = "00120 Vatican City",
                city = "Rome", country = "Italy", countryCode = "IT", flag = "🇮🇹",
                lat = 41.9065, lng = 12.4536,
                category = SpotCategory.MUSEUM,
                rating = 4.8, reviewCountText = "89k",
                imageUrl = "https://images.unsplash.com/photo-1531572753322-ad063cecc140?w=700&q=80",
                sourceType = SourceType.NOTES,
                sourceTitle = "Italy trip 2026 notes",
                defaultDurationMinutes = 180,
                listIds = listOf("list_rome")
            ),
            Spot(
                id = "rome_spagna",
                name = "Piazza di Spagna",
                description = "Celebrated square featuring the famous 135-step Spanish Steps and Fontana della Barcaccia.",
                address = "Piazza di Spagna, 00187 Roma RM, Italy",
                city = "Rome", country = "Italy", countryCode = "IT", flag = "🇮🇹",
                lat = 41.9057, lng = 12.4823,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.7, reviewCountText = "64k",
                imageUrl = "https://images.unsplash.com/photo-1529260830199-42c24126f198?w=700&q=80",
                sourceType = SourceType.SCREENSHOT,
                sourceTitle = "Camera roll import",
                defaultDurationMinutes = 60,
                listIds = listOf("list_rome")
            ),
            Spot(
                id = "rome_campo",
                name = "Mercato di Campo de' Fiori",
                description = "Bustling historic square hosting a vibrant morning produce, spice, and flower market.",
                address = "Piazza Campo de' Fiori, 00186 Roma RM, Italy",
                city = "Rome", country = "Italy", countryCode = "IT", flag = "🇮🇹",
                lat = 41.8956, lng = 12.4722,
                category = SpotCategory.SHOPPING,
                rating = 4.6, reviewCountText = "31k",
                imageUrl = "https://images.unsplash.com/photo-1534445867742-43195f401b6c?w=700&q=80",
                sourceType = SourceType.INSTAGRAM,
                sourceTitle = "@foodie_roma · Morning markets",
                defaultDurationMinutes = 60,
                listIds = listOf("list_rome")
            ),
            Spot(
                id = "rome_eustachio",
                name = "Sant'Eustachio Il Caffè",
                description = "Beloved 1938 espresso bar famed for wood-roasted beans and velvety Gran Caffè.",
                address = "Piazza di S. Eustachio, 82, 00186 Roma RM, Italy",
                city = "Rome", country = "Italy", countryCode = "IT", flag = "🇮🇹",
                lat = 41.8982, lng = 12.4754,
                category = SpotCategory.CAFE,
                rating = 4.7, reviewCountText = "12.4k",
                imageUrl = "https://images.unsplash.com/photo-1495474472287-4d71bcdd2085?w=700&q=80",
                sourceType = SourceType.TIKTOK,
                sourceTitle = "@coffee_in_italy · Best Espresso",
                defaultDurationMinutes = 45,
                isUnsorted = true
            ),

            // PARIS SPOTS (matching ImportExplore.mp4 @wander_luxe 10 spots!)
            Spot(
                id = "paris_deux_magots",
                name = "Les Deux Magots",
                description = "Opened in 1885, this iconic Saint-Germain brasserie serves traditional French fare in airy charm.",
                address = "6 Place Saint-Germain des Prés, 75006 Paris, France",
                city = "Paris", country = "France", countryCode = "FR", flag = "🇫🇷",
                lat = 48.8540, lng = 2.3331,
                category = SpotCategory.CAFE,
                rating = 4.6, reviewCountText = "18.2k",
                imageUrl = "https://images.unsplash.com/photo-1554118811-1e0d58224f24?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "happy paris fashion week fam #paristravel",
                defaultDurationMinutes = 75,
                listIds = listOf("list_paris")
            ),
            Spot(
                id = "paris_garnier",
                name = "Palais Garnier",
                description = "Italian-style 19th-century opera house with ceiling painted by Marc Chagall & gilded grand staircase.",
                address = "Place de l'Opéra, 75009 Paris, France",
                city = "Paris", country = "France", countryCode = "FR", flag = "🇫🇷",
                lat = 48.8720, lng = 2.3316,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.8, reviewCountText = "52.1k",
                imageUrl = "https://images.unsplash.com/photo-1584266337361-679ae80c8519?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "happy paris fashion week fam #paristravel",
                defaultDurationMinutes = 90,
                listIds = listOf("list_paris")
            ),
            Spot(
                id = "paris_flore",
                name = "Café de Flore",
                description = "Long-running Art Deco coffeehouse & literary haunt serving classic hot chocolate and croissants.",
                address = "172 Boulevard Saint-Germain, 75006 Paris, France",
                city = "Paris", country = "France", countryCode = "FR", flag = "🇫🇷",
                lat = 48.8541, lng = 2.3326,
                category = SpotCategory.CAFE,
                rating = 4.5, reviewCountText = "21.9k",
                imageUrl = "https://images.unsplash.com/photo-1509042239860-f550ce710b93?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "happy paris fashion week fam #paristravel",
                defaultDurationMinutes = 60,
                listIds = listOf("list_paris")
            ),
            Spot(
                id = "paris_fontaine_mars",
                name = "La Fontaine de Mars",
                description = "Steak, fries, cassoulet & southwest French classics in a checkered-tablecloth bistro with patio.",
                address = "129 Rue Saint-Dominique, 75007 Paris, France",
                city = "Paris", country = "France", countryCode = "FR", flag = "🇫🇷",
                lat = 48.8583, lng = 2.3025,
                category = SpotCategory.RESTAURANT,
                rating = 4.7, reviewCountText = "4.6k",
                imageUrl = "https://images.unsplash.com/photo-1414235077428-338989a2e8c0?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "happy paris fashion week fam #paristravel",
                defaultDurationMinutes = 90,
                listIds = listOf("list_paris")
            ),
            Spot(
                id = "paris_eiffel",
                name = "Eiffel Tower",
                description = "Gustave Eiffel's iconic wrought-iron 1889 tower with sweeping Champ de Mars & Trocadéro views.",
                address = "Champ de Mars, 5 Av. Anatole France, 75007 Paris, France",
                city = "Paris", country = "France", countryCode = "FR", flag = "🇫🇷",
                lat = 48.8584, lng = 2.2945,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.8, reviewCountText = "210k",
                imageUrl = "https://images.unsplash.com/photo-1511739001486-6bfe10ce785f?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "happy paris fashion week fam #paristravel",
                defaultDurationMinutes = 120,
                listIds = listOf("list_paris")
            ),
            Spot(
                id = "paris_berthillon",
                name = "Berthillon",
                description = "Iconic Île Saint-Louis tea room serving artisan Parisian ice creams, sorbets & pastries.",
                address = "29-31 Rue Saint-Louis en l'Île, 75004 Paris, France",
                city = "Paris", country = "France", countryCode = "FR", flag = "🇫🇷",
                lat = 48.8517, lng = 2.3567,
                category = SpotCategory.CAFE,
                rating = 4.7, reviewCountText = "9.8k",
                imageUrl = "https://images.unsplash.com/photo-1501443762994-82bd5dace89a?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "happy paris fashion week fam #paristravel",
                defaultDurationMinutes = 45,
                isUnsorted = true
            ),

            // JAPAN SPOTS (matching ImportMapsList.mp4 "Tokyo Eats")
            Spot(
                id = "tokyo_sushi_saito",
                name = "Sushi Saito",
                description = "Consistently hailed as the pinnacle of Edomae sushi, this intimate Roppongi counter is legendary.",
                address = "Ark Hills South Tower 1F, 1-4-5 Roppongi, Minato-ku, Tokyo",
                city = "Tokyo", country = "Japan", countryCode = "JP", flag = "🇯🇵",
                lat = 35.6655, lng = 139.7390,
                category = SpotCategory.RESTAURANT,
                rating = 4.9, reviewCountText = "9.5k",
                imageUrl = "https://images.unsplash.com/photo-1579871494447-9811cf80d66c?w=700&q=80",
                sourceType = SourceType.GOOGLE_MAPS,
                sourceTitle = "Tokyo eats · Google Maps List",
                defaultDurationMinutes = 120,
                listIds = listOf("list_tokyo")
            ),
            Spot(
                id = "kyoto_kikunoi",
                name = "Kikunoi Honten",
                description = "A 3-Michelin-starred Kyoto institution delivering seasonal kaiseki artistry in Higashiyama.",
                address = "459 Shimokawaracho, Higashiyama Ward, Kyoto",
                city = "Kyoto", country = "Japan", countryCode = "JP", flag = "🇯🇵",
                lat = 35.0005, lng = 135.7815,
                category = SpotCategory.RESTAURANT,
                rating = 4.8, reviewCountText = "3.4k",
                imageUrl = "https://images.unsplash.com/photo-1580822184713-fc5400e7fe10?w=700&q=80",
                sourceType = SourceType.GOOGLE_MAPS,
                sourceTitle = "Tokyo eats · Google Maps List",
                defaultDurationMinutes = 150,
                listIds = listOf("list_tokyo")
            ),
            Spot(
                id = "tokyo_imahan",
                name = "Ningyocho Imahan",
                description = "A legendary Tokyo restaurant since 1895, famous for melt-in-your-mouth A5 Wagyu sukiyaki.",
                address = "2-9-12 Nihonbashiningyocho, Chuo City, Tokyo",
                city = "Tokyo", country = "Japan", countryCode = "JP", flag = "🇯🇵",
                lat = 35.6862, lng = 139.7825,
                category = SpotCategory.RESTAURANT,
                rating = 4.8, reviewCountText = "6.2k",
                imageUrl = "https://images.unsplash.com/photo-1553621042-f6e147245754?w=700&q=80",
                sourceType = SourceType.GOOGLE_MAPS,
                sourceTitle = "Tokyo eats · Google Maps List",
                defaultDurationMinutes = 105,
                listIds = listOf("list_tokyo")
            ),
            Spot(
                id = "tokyo_sensoji",
                name = "Senso-ji Temple",
                description = "Tokyo's oldest Buddhist temple in Asakusa, approached via lantern-lit Kaminarimon & Nakamise-dori.",
                address = "2-3-1 Asakusa, Taito City, Tokyo",
                city = "Tokyo", country = "Japan", countryCode = "JP", flag = "🇯🇵",
                lat = 35.7148, lng = 139.7967,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.8, reviewCountText = "84k",
                imageUrl = "https://images.unsplash.com/photo-1545569341-9eb8b30979d9?w=700&q=80",
                sourceType = SourceType.TIKTOK,
                sourceTitle = "@tokyo_bites · Asakusa Morning Walk",
                defaultDurationMinutes = 90,
                isUnsorted = true
            ),
            Spot(
                id = "osaka_dotonbori",
                name = "Dotonbori Canal & Takoyaki",
                description = "Neon-lit canal district in Osaka famous for street-side takoyaki, okonomiyaki, and Glico sign.",
                address = "1 Chome Dotonbori, Chuo Ward, Osaka",
                city = "Osaka", country = "Japan", countryCode = "JP", flag = "🇯🇵",
                lat = 34.6687, lng = 135.5013,
                category = SpotCategory.ENTERTAINMENT,
                rating = 4.7, reviewCountText = "62k",
                imageUrl = "https://images.unsplash.com/photo-1590559899731-a382839e5549?w=700&q=80",
                sourceType = SourceType.GOOGLE_MAPS,
                sourceTitle = "Tokyo eats · Google Maps List",
                defaultDurationMinutes = 120,
                listIds = listOf("list_tokyo")
            ),

            // BARCELONA SPOTS (matching CreateTrip.mp4 AI research cards!)
            Spot(
                id = "bcn_sagrada",
                name = "La Sagrada Família",
                description = "Antoni Gaudí's soaring modernist basilica bathed in kaleidoscopic stained-glass light.",
                address = "C/ de Mallorca, 401, L'Eixample, 08013 Barcelona, Spain",
                city = "Barcelona", country = "Spain", countryCode = "ES", flag = "🇪🇸",
                lat = 41.4036, lng = 2.1744,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.9, reviewCountText = "165k",
                imageUrl = "https://images.unsplash.com/photo-1583422409516-2895a77efded?w=700&q=80",
                sourceType = SourceType.INSTAGRAM,
                sourceTitle = "@bcn_locals · Gaudí Guide",
                defaultDurationMinutes = 120,
                listIds = listOf("list_barcelona")
            ),
            Spot(
                id = "bcn_granja_viader",
                name = "Granja M. Viader",
                description = "Historic 1870 Gothic Quarter creamery famous for thick Spanish hot chocolate & churros.",
                address = "Carrer d'en Xuclà, 4, Ciutat Vella, 08001 Barcelona, Spain",
                city = "Barcelona", country = "Spain", countryCode = "ES", flag = "🇪🇸",
                lat = 41.3836, lng = 2.1705,
                category = SpotCategory.CAFE,
                rating = 4.7, reviewCountText = "6.9k",
                imageUrl = "https://images.unsplash.com/photo-1544787219-7f47ccb76574?w=700&q=80",
                sourceType = SourceType.WEB,
                sourceTitle = "Local Barcelona Travel Blog",
                defaultDurationMinutes = 50,
                listIds = listOf("list_barcelona")
            ),
            Spot(
                id = "bcn_placa_reial",
                name = "Plaça Reial",
                description = "Palm-lined neoclassical square off La Rambla with Gaudí lampposts and lively tapas arcades.",
                address = "Plaça Reial, Ciutat Vella, 08002 Barcelona, Spain",
                city = "Barcelona", country = "Spain", countryCode = "ES", flag = "🇪🇸",
                lat = 41.3801, lng = 2.1752,
                category = SpotCategory.BAR,
                rating = 4.6, reviewCountText = "44k",
                imageUrl = "https://images.unsplash.com/photo-1539037116277-4db20889f2d4?w=700&q=80",
                sourceType = SourceType.TIKTOK,
                sourceTitle = "@tapas_barcelona · Nightlife",
                defaultDurationMinutes = 75,
                isUnsorted = true
            ),

            // BALI SPOTS
            Spot(
                id = "bali_uluwatu",
                name = "Uluwatu Cliff Temple",
                description = "Dramatic Balinese sea temple perched 70 meters above crashing Indian Ocean surf.",
                address = "Pecatu, South Kuta, Badung Regency, Bali, Indonesia",
                city = "Bali", country = "Indonesia", countryCode = "ID", flag = "🇮🇩",
                lat = -8.8291, lng = 115.0849,
                category = SpotCategory.ATTRACTIONS,
                rating = 4.8, reviewCountText = "39k",
                imageUrl = "https://images.unsplash.com/photo-1537996194471-e657df975ab4?w=700&q=80",
                sourceType = SourceType.EXPLORE,
                sourceTitle = "@bali_diaries · Golden Hour Cliffs",
                defaultDurationMinutes = 120,
                listIds = listOf("list_bali")
            ),
            Spot(
                id = "bali_crate_cafe",
                name = "Crate Cafe Canggu",
                description = "Open-air Brutalist surf cafe overlooking rice paddies with smoothie bowls & flat whites.",
                address = "Jl. Canggu Padang Linjong No.49F, Canggu, Bali",
                city = "Bali", country = "Indonesia", countryCode = "ID", flag = "🇮🇩",
                lat = -8.6478, lng = 115.1385,
                category = SpotCategory.CAFE,
                rating = 4.7, reviewCountText = "7.8k",
                imageUrl = "https://images.unsplash.com/photo-1525351484163-7529414344d8?w=700&q=80",
                sourceType = SourceType.INSTAGRAM,
                sourceTitle = "@bali_diaries · Canggu Mornings",
                defaultDurationMinutes = 75,
                listIds = listOf("list_bali")
            ),
            Spot(
                id = "bali_tegallalang",
                name = "Tegallalang Rice Terrace",
                description = "Lush emerald terraced hillsides north of Ubud sculpted with ancient subak irrigation.",
                address = "Jl. Raya Tegallalang, Gianyar Regency, Bali",
                city = "Bali", country = "Indonesia", countryCode = "ID", flag = "🇮🇩",
                lat = -8.4312, lng = 115.2792,
                category = SpotCategory.PARKS,
                rating = 4.7, reviewCountText = "51k",
                imageUrl = "https://images.unsplash.com/photo-1518548419970-58e3b4079ab2?w=700&q=80",
                sourceType = SourceType.TIKTOK,
                sourceTitle = "@bali_diaries · Ubud Sunrise",
                defaultDurationMinutes = 120,
                isUnsorted = true
            )
        )

        val trips = listOf(
            Trip(
                id = "trip_italy_group",
                title = "Italy Group Trip",
                destination = "Rome",
                country = "Italy",
                countryCode = "IT",
                flag = "🇮🇹",
                coverUrl = "https://images.unsplash.com/photo-1552832230-c0197dd311b5?w=800&q=80",
                dateRangeText = "Jun 1 - Jun 3",
                days = listOf(
                    TripDay(
                        dayNumber = 1,
                        areaTitle = "Roma Ancient Core",
                        startHour = 9,
                        startMinute = 0,
                        stops = listOf(
                            TripStop("rome_colosseum", "9:00 AM", 150, 10, 800, TransportMode.WALKING),
                            TripStop("rome_forum", "11:45 AM", 120, 16, 1250, TransportMode.WALKING),
                            TripStop("rome_pantheon", "2:15 PM", 75, 8, 600, TransportMode.WALKING),
                            TripStop("rome_trevi", "3:45 PM", 60, 0, 0, TransportMode.WALKING)
                        )
                    ),
                    TripDay(
                        dayNumber = 2,
                        areaTitle = "Rome City Center & Vatican",
                        startHour = 9,
                        startMinute = 30,
                        stops = listOf(
                            TripStop("rome_vatican", "9:30 AM", 180, 18, 2400, TransportMode.TRANSIT),
                            TripStop("rome_spagna", "1:00 PM", 60, 14, 1100, TransportMode.WALKING),
                            TripStop("rome_campo", "2:30 PM", 75, 0, 0, TransportMode.WALKING)
                        )
                    )
                ),
                unplannedSpotIds = listOf("rome_eustachio"),
                lodgings = listOf(
                    TripLodging(
                        id = "lodging_iq_roma",
                        name = "iQ Hotel Roma",
                        type = LodgingType.HOTEL,
                        city = "Rome",
                        rating = 4.8,
                        reviewCount = 812,
                        imageUrl = "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=500&q=80",
                        lat = 41.9008,
                        lng = 12.4945,
                        checkInDay = 1,
                        checkOutDay = 3
                    )
                ),
                collaborators = defaultCollaborators,
                inviteCode = "23fs45",
                interests = listOf("Popular", "History", "Foodie"),
                tripNotes = "Slow mornings · One great dinner each night · Walkable stops"
            ),
            Trip(
                id = "trip_paris_weekend",
                title = "Paris Café & Culture",
                destination = "Paris",
                country = "France",
                countryCode = "FR",
                flag = "🇫🇷",
                coverUrl = "https://images.unsplash.com/photo-1502602898657-3e91760cbb34?w=800&q=80",
                dateRangeText = "Sep 12 - Sep 14",
                days = listOf(
                    TripDay(
                        dayNumber = 1,
                        areaTitle = "Saint-Germain & Seine",
                        startHour = 9,
                        startMinute = 30,
                        stops = listOf(
                            TripStop("paris_deux_magots", "9:30 AM", 75, 4, 250, TransportMode.WALKING),
                            TripStop("paris_flore", "11:00 AM", 60, 22, 1800, TransportMode.WALKING),
                            TripStop("paris_berthillon", "12:30 PM", 45, 0, 0, TransportMode.WALKING)
                        )
                    ),
                    TripDay(
                        dayNumber = 2,
                        areaTitle = "Opéra to Eiffel Tower",
                        startHour = 10,
                        startMinute = 0,
                        stops = listOf(
                            TripStop("paris_garnier", "10:00 AM", 90, 18, 3200, TransportMode.TRANSIT),
                            TripStop("paris_fontaine_mars", "12:30 PM", 90, 10, 750, TransportMode.WALKING),
                            TripStop("paris_eiffel", "2:15 PM", 120, 0, 0, TransportMode.WALKING)
                        )
                    )
                ),
                collaborators = defaultCollaborators.take(2),
                inviteCode = "pr9921",
                interests = listOf("Popular", "Museums", "Foodie")
            )
        )

        val reels = listOf(
            ExploreReel(
                id = "reel_paris_10",
                creatorHandle = "@wander_luxe",
                creatorRole = "Travel creator",
                caption = "happy paris fashion week fam #paristravel #parisguide #cafedeflore",
                country = "France",
                city = "Paris",
                flag = "🇫🇷",
                filterCategory = "Cafe",
                coverUrl = "https://images.unsplash.com/photo-1511739001486-6bfe10ce785f?w=1000&q=85",
                accentHex = 0xFF00A3FF,
                viewsText = "660.2k",
                likesCount = 82700,
                isBookmarked = true,
                spotIds = listOf(
                    "paris_deux_magots", "paris_garnier", "paris_flore",
                    "paris_fontaine_mars", "paris_eiffel", "paris_berthillon"
                )
            ),
            ExploreReel(
                id = "reel_rome_iconic",
                creatorHandle = "@roma_segreta",
                creatorRole = "Local guide",
                caption = "The most iconic places to visit in Rome before 10am #rometravel #italyguide",
                country = "Italy",
                city = "Rome",
                flag = "🇮🇹",
                filterCategory = "Attractions",
                coverUrl = "https://images.unsplash.com/photo-1552832230-c0197dd311b5?w=1000&q=85",
                accentHex = 0xFFFF4569,
                viewsText = "1.2M",
                likesCount = 149300,
                spotIds = listOf(
                    "rome_colosseum", "rome_pantheon", "rome_trevi",
                    "rome_spagna", "rome_campo", "rome_eustachio"
                )
            ),
            ExploreReel(
                id = "reel_tokyo_eats",
                creatorHandle = "@tokyo_bites",
                creatorRole = "Foodie creator",
                caption = "3 iconic places to have lunch & dinner in Japan #tokyoeats #japanfood",
                country = "Japan",
                city = "Tokyo",
                flag = "🇯🇵",
                filterCategory = "Restaurant",
                coverUrl = "https://images.unsplash.com/photo-1540959733332-eab4deabeeaf?w=1000&q=85",
                accentHex = 0xFFFF9D00,
                viewsText = "894.5k",
                likesCount = 104200,
                spotIds = listOf("tokyo_sushi_saito", "kyoto_kikunoi", "tokyo_imahan", "tokyo_sensoji", "osaka_dotonbori")
            ),
            ExploreReel(
                id = "reel_bcn_gems",
                creatorHandle = "@bcn_locals",
                creatorRole = "Travel creator",
                caption = "Gothic Quarter hot chocolate, Gaudí light & late tapas #barcelona #spain",
                country = "Spain",
                city = "Barcelona",
                flag = "🇪🇸",
                filterCategory = "Cafe",
                coverUrl = "https://images.unsplash.com/photo-1583422409516-2895a77efded?w=1000&q=85",
                accentHex = 0xFF00BBA6,
                viewsText = "412.8k",
                likesCount = 51400,
                spotIds = listOf("bcn_sagrada", "bcn_granja_viader", "bcn_placa_reial")
            ),
            ExploreReel(
                id = "reel_bali_slow",
                creatorHandle = "@bali_diaries",
                creatorRole = "Island nomad",
                caption = "Beach clubs, cliff temples & Canggu coffee mornings #bali #ubud #uluwatu",
                country = "Indonesia",
                city = "Bali",
                flag = "🇮🇩",
                filterCategory = "Attractions",
                coverUrl = "https://images.unsplash.com/photo-1537996194471-e657df975ab4?w=1000&q=85",
                accentHex = 0xFF34C759,
                viewsText = "530.1k",
                likesCount = 67900,
                spotIds = listOf("bali_uluwatu", "bali_crate_cafe", "bali_tegallalang")
            )
        )

        val flights = listOf(
            TrackedFlight(
                id = "fl_jfk_fco",
                airlineCode = "AZ",
                airlineName = "ITA Airways",
                flightNumber = "AZ 609",
                fromIata = "JFK",
                fromCity = "New York",
                fromCountryCode = "US",
                fromLat = 40.6413,
                fromLng = -73.7781,
                toIata = "FCO",
                toCity = "Rome",
                toCountryCode = "IT",
                toLat = 41.8003,
                toLng = 12.2389,
                departureDate = "Jun 1, 2026",
                departureTime = "4:25 PM",
                arrivalTime = "6:45 AM +1",
                durationText = "8h 20m",
                distanceKm = 6889,
                status = FlightStatus.IN_AIR,
                progressFraction = 0.62f
            ),
            TrackedFlight(
                id = "fl_lhr_hnd",
                airlineCode = "JL",
                airlineName = "Japan Airlines",
                flightNumber = "JL 044",
                fromIata = "LHR",
                fromCity = "London",
                fromCountryCode = "GB",
                fromLat = 51.4700,
                fromLng = -0.4543,
                toIata = "HND",
                toCity = "Tokyo",
                toCountryCode = "JP",
                toLat = 35.5494,
                toLng = 139.7798,
                departureDate = "Oct 10, 2026",
                departureTime = "7:15 PM",
                arrivalTime = "5:05 PM +1",
                durationText = "13h 50m",
                distanceKm = 9588,
                status = FlightStatus.ON_TIME,
                progressFraction = 0.0f
            )
        )

        val importHistory = listOf(
            ImportHistoryEntry(
                id = "imp_1",
                title = "happy paris fashion week fam",
                sourceType = SourceType.EXPLORE,
                sourceUrlOrSummary = "rhyme.travel/explore/paris-10",
                spotIds = listOf("paris_deux_magots", "paris_garnier", "paris_flore", "paris_fontaine_mars", "paris_eiffel"),
                timestampText = "2h ago"
            ),
            ImportHistoryEntry(
                id = "imp_2",
                title = "Tokyo eats · Shared Maps List",
                sourceType = SourceType.GOOGLE_MAPS,
                sourceUrlOrSummary = "maps.app.goo.gl/tokyoeats",
                spotIds = listOf("tokyo_sushi_saito", "kyoto_kikunoi", "tokyo_imahan"),
                timestampText = "Yesterday"
            )
        )

        return PersistedAppState(
            spots = spots,
            lists = lists,
            folders = folders,
            trips = trips,
            reels = reels,
            flights = flights,
            importHistory = importHistory,
            profile = UserProfile()
        )
    }

    val sampleHotelsByCity: Map<String, List<TripLodging>> = mapOf(
        "Rome" to listOf(
            TripLodging("h_iq_roma", "iQ Hotel Roma", LodgingType.HOTEL, "Rome", 4.8, 812, "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=500&q=80", 41.9008, 12.4945),
            TripLodging("h_augusta", "Augusta Lucilla Palace", LodgingType.HOTEL, "Rome", 4.6, 612, "https://images.unsplash.com/photo-1551882547-ff40c63fe5fa?w=500&q=80", 41.9012, 12.4961),
            TripLodging("h_ripa", "Hotel Ripa Roma", LodgingType.HOTEL, "Rome", 4.7, 540, "https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?w=500&q=80", 41.8845, 12.4712),
            TripLodging("h_artemide", "Hotel Artemide", LodgingType.HOTEL, "Rome", 4.9, 1240, "https://images.unsplash.com/photo-1542314831-068cd1dbfeeb?w=500&q=80", 41.9016, 12.4932)
        ),
        "Paris" to listOf(
            TripLodging("h_hoxton_paris", "The Hoxton, Paris", LodgingType.HOTEL, "Paris", 4.7, 945, "https://images.unsplash.com/photo-1551882547-ff40c63fe5fa?w=500&q=80", 48.8698, 2.3469),
            TripLodging("h_relais_christine", "Relais Christine Saint-Germain", LodgingType.HOTEL, "Paris", 4.9, 620, "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=500&q=80", 48.8548, 2.3396)
        ),
        "Tokyo" to listOf(
            TripLodging("h_hoshinoya_tokyo", "HOSHINOYA Tokyo", LodgingType.HOTEL, "Tokyo", 4.9, 730, "https://images.unsplash.com/photo-1542314831-068cd1dbfeeb?w=500&q=80", 35.6872, 139.7649),
            TripLodging("h_trunk_shibuya", "TRUNK (HOTEL) Cat Street", LodgingType.HOTEL, "Tokyo", 4.7, 580, "https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?w=500&q=80", 35.6648, 139.7051)
        )
    )
}
