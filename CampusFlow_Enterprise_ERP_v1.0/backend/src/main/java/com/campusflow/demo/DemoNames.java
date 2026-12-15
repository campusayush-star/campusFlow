package com.campusflow.demo;

import java.util.List;
import java.util.Random;

/** Fictional names for demonstration records. Any resemblance to real people is coincidental. */
final class DemoNames {
    private DemoNames() {}

    static final List<String> GIRLS = List.of("Aanya", "Diya", "Ishita", "Kavya", "Meera", "Navya", "Pari", "Riya", "Saanvi", "Tara",
            "Anika", "Avni", "Myra", "Siya", "Zoya", "Prisha", "Kiara", "Aditi", "Nandini", "Shreya", "Ira", "Mahi", "Vanya", "Ritika");
    static final List<String> BOYS = List.of("Aarav", "Vihaan", "Arjun", "Reyansh", "Kabir", "Dhruv", "Ishaan", "Aditya", "Krish", "Vivaan",
            "Ayaan", "Rudra", "Shaurya", "Atharv", "Yash", "Arnav", "Rohan", "Kunal", "Siddharth", "Pranav", "Dev", "Harsh", "Neel", "Om");
    static final List<String> SURNAMES = List.of("Sharma", "Verma", "Gupta", "Srivastava", "Mishra", "Tiwari", "Pandey", "Yadav", "Singh", "Shukla",
            "Agarwal", "Chaturvedi", "Dubey", "Tripathi", "Saxena", "Rastogi", "Iyer", "Nair", "Reddy", "Menon", "Kulkarni", "Joshi", "Patel", "Das",
            "Khan", "Siddiqui", "Fernandes", "Bose", "Mukherjee", "Chauhan");
    static final List<String> MEN = List.of("Rajesh", "Sanjay", "Amit", "Vikas", "Manoj", "Rakesh", "Suresh", "Anil", "Deepak", "Alok",
            "Pradeep", "Naveen", "Ashok", "Ramesh", "Vinod", "Harish", "Mohit", "Gaurav", "Nitin", "Imran");
    static final List<String> WOMEN = List.of("Sunita", "Anjali", "Neha", "Pooja", "Rekha", "Kiran", "Seema", "Priya", "Shalini", "Meenakshi",
            "Asha", "Ritu", "Swati", "Nidhi", "Lata", "Farah", "Geeta", "Shweta", "Vandana", "Archana");

    static String pick(Random r, List<String> l) { return l.get(r.nextInt(l.size())); }
}
