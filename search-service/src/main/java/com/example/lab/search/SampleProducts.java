package com.example.lab.search;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Synthetic sample data for the lab (invented titles and authors). */
final class SampleProducts {

	private static final String[][] ROWS = {
			{"The Quiet Harbour", "Maren Voss", "A fishing town keeps one secret too many.", "12.99", "fiction"},
			{"Letters from the Orchard", "Tomas Brandt", "Three generations write to each other across one summer.", "14.50", "fiction"},
			{"The Salt Road", "Ines Calder", "A trader crosses the desert with a map nobody trusts.", "16.95", "fiction"},
			{"Night Trains to Nowhere", "Maren Voss", "Short stories set on the last trains of the evening.", "11.00", "fiction"},
			{"A Brief Guide to Clouds", "Peter Lindqvist", "Reading the sky, one cloud type at a time.", "19.90", "nature"},
			{"Birds of the Estuary", "Hanna Roos", "A field guide to the waders and gulls of the coast.", "24.95", "nature"},
			{"The Moss Handbook", "Hanna Roos", "Small plants, patient observation.", "17.50", "nature"},
			{"Cooking with Three Ingredients", "Luca Ferrante", "Fast dinners that need no shopping list.", "21.00", "cooking"},
			{"The Bread Year", "Anika Holm", "Twelve months of sourdough, seasonal and simple.", "23.50", "cooking"},
			{"Soup for Every Season", "Anika Holm", "Forty soups, from spring greens to winter roots.", "18.95", "cooking"},
			{"Understanding Distributed Systems", "Priya Raman", "Consensus, replication and failure in plain language.", "39.00", "technology"},
			{"Kubernetes in Practice", "Daniel Okafor", "Running real workloads on a cluster, step by step.", "44.95", "technology"},
			{"Search Engines Explained", "Priya Raman", "How indexing, ranking and relevance really work.", "36.50", "technology"},
			{"The Cache Handbook", "Daniel Okafor", "When to cache, what to cache and how to invalidate.", "29.90", "technology"},
			{"Atlas of Forgotten Islands", "Ines Calder", "Maps and stories of places that left the charts.", "32.00", "travel"},
			{"Slow Trains of Europe", "Tomas Brandt", "Twenty rail journeys with time to look out of the window.", "27.50", "travel"},
			{"A Weekend in Every City", "Luca Ferrante", "Short itineraries for people with little time.", "22.95", "travel"},
			{"The Lighthouse Keeper's Daughter", "Maren Voss", "A coming-of-age story on a windswept rock.", "13.50", "fiction"},
			{"History of the Printing Press", "Peter Lindqvist", "How movable type changed who could read.", "26.00", "history"},
			{"Merchants of the Northern Sea", "Hanna Roos", "Trade, ships and cities of the old Hanseatic world.", "28.95", "history"},
			{"The Quiet Revolution", "Anika Holm", "Everyday inventions that rearranged daily life.", "24.00", "history"},
			{"Drawing for Beginners", "Tomas Brandt", "Lines, shapes and shadows in thirty lessons.", "15.95", "art"},
			{"Colour and Light", "Ines Calder", "A painter explains how colours behave next to each other.", "34.00", "art"},
			{"Garden Notes", "Luca Ferrante", "A year of small decisions in a small garden.", "16.50", "nature"},
	};

	private SampleProducts() {
	}

	static List<Product> all() {
		List<Product> products = new ArrayList<>();
		for (int i = 0; i < ROWS.length; i++) {
			String[] row = ROWS[i];
			products.add(new Product(String.format("sample-%03d", i + 1), row[0], row[1], row[2], new BigDecimal(row[3]), row[4]));
		}
		return products;
	}
}
