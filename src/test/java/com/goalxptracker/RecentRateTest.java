/*
 * Copyright (c) 2026, melon-hub
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.goalxptracker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.DoubleUnaryOperator;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Plays made up training into {@link RecentRate} and checks how far out its XP/hr is, a minute at a time. The XP/hr it
 * should say is what the current method gives in the long run, banking included. The sizes and times in here are
 * made up to be hard, apart from the XP of the minigames, which is the wiki's.
 */
public class RecentRateTest
{
	private static final int MINUTE = 60;
	private static final int HOUR = 3600;
	private static final int SEEDS = 12;

	/** Someone training. Everything it does takes time, and moves the clock on. */
	private static class Training
	{
		private final Random random;
		private final List<double[]> drops = new ArrayList<>();
		private double clock;
		private double from;
		private double until = -1;
		private DoubleUnaryOperator truth;
		private double loggedOut;
		private final List<double[]> lamps = new ArrayList<>();

		private Training(int seed)
		{
			random = new Random(seed);
		}

		private double between(double low, double high)
		{
			return low + random.nextDouble() * (high - low);
		}

		private void drop(double xp)
		{
			drops.add(new double[]{clock, xp, loggedOut});
			loggedOut = 0;
		}

		/** An action every 2.4 seconds, of which one in four gives XP. */
		private Training steady(double minutes, double perHour)
		{
			final double end = clock + minutes * MINUTE;
			while (clock + 2.4 <= end)
			{
				clock += 2.4;
				if (random.nextInt(4) == 0)
				{
					drop(perHour * 2.4 / HOUR * 4);
				}
			}
			clock = end;
			return this;
		}

		/** Inventories of actions that always give XP, with a walk to the bank after each. */
		private Training inventories(double minutes, int actions, double each, double xp, double bankLow, double bankHigh)
		{
			for (final double end = clock + minutes * MINUTE; clock < end; )
			{
				for (int i = 0; i < actions; i++)
				{
					clock += each * between(0.9, 1.15);
					drop(xp);
				}
				pause(between(bankLow, bankHigh) / MINUTE);
			}
			return this;
		}

		/** One drop every so many minutes. */
		private Training lumps(double minutes, double every, double wobble, double perHour)
		{
			for (final double end = clock + minutes * MINUTE; clock < end; )
			{
				clock += every * MINUTE * between(1 - wobble, 1 + wobble);
				drop(perHour * every / MINUTE);
			}
			return this;
		}

		/** Small drops and then a big reward. */
		private Training rounds(double minutes, int small, double low, double high, double xp, double reward, double restLow, double restHigh)
		{
			for (final double end = clock + minutes * MINUTE; clock < end; )
			{
				for (int i = 0; i < small; i++)
				{
					clock += between(low, high);
					drop(xp);
				}
				clock += 5;
				drop(reward);
				pause(between(restLow, restHigh) / MINUTE);
			}
			return this;
		}

		private Training foundry(double minutes)
		{
			return rounds(minutes, 83, 1.8, 3, 4, 9000, 25, 50);
		}

		private Training pause(double minutes)
		{
			clock += minutes * MINUTE;
			return this;
		}

		private Training logOut(double minutes)
		{
			loggedOut = minutes * MINUTE;
			return pause(minutes);
		}

		/** A lamp or quest reward, at any time already played or still to come. */
		private Training lamp(double minute, double xp)
		{
			lamps.add(new double[]{minute * MINUTE, xp, 0});
			return this;
		}

		/** Checked from this many minutes from now, against this XP/hr. */
		private Training expect(double after, double perHour)
		{
			return expect(after, t -> perHour);
		}

		private Training expect(double after, DoubleUnaryOperator perHour)
		{
			from = clock + after * MINUTE;
			truth = perHour;
			return this;
		}

		private double average()
		{
			return drops.stream().mapToDouble(d -> d[1]).sum() * HOUR / clock;
		}

		private double highest()
		{
			final List<double[]> all = new ArrayList<>(drops);
			all.addAll(lamps);
			all.sort(Comparator.comparingDouble(d -> d[0]));
			final RecentRate rate = new RecentRate();
			double highest = 0;
			for (double[] drop : all)
			{
				rate.add((int) Math.round(drop[1]), Math.round(drop[0] * 1000));
				highest = rate.isReady() && drop[0] > 10 * MINUTE ? Math.max(highest, rate.getXp() * (double) HOUR / rate.getSeconds()) : highest;
			}
			return highest;
		}

		/** How far out the time left is at every minute checked, in percent. */
		private List<Double> play()
		{
			drops.addAll(lamps);
			drops.sort(Comparator.comparingDouble(d -> d[0]));
			final List<Double> errors = new ArrayList<>();
			final RecentRate rate = new RecentRate();
			final double first = drops.get(0)[0];
			double away = 0;
			double total = 0;
			double check = from;
			for (int i = 0; i < drops.size(); i++)
			{
				final double[] drop = drops.get(i);
				away += drop[2];
				total += drop[1];
				rate.add((int) Math.round(drop[1]), Math.round((drop[0] - first - away) * 1000));
				final double next = i + 1 < drops.size() ? drops.get(i + 1)[0] - drops.get(i + 1)[2] : clock;
				check = Math.max(check, i + 1 < drops.size() ? 0 : check);
				for (; check < next && check < clock; check += MINUTE)
				{
					if (check < drop[0])
					{
						continue;
					}
					final double shown = rate.isReady() ? rate.getXp() * (double) HOUR / rate.getSeconds() : total * HOUR / Math.max(MINUTE, check - first - away);
					errors.add(Math.abs(truth.applyAsDouble(check) / shown - 1) * 100);
				}
			}
			assertFalse("nothing was checked", errors.isEmpty());
			return errors;
		}
	}

	/** The seconds one lap, round or trip takes, and its XP drops. XP and lap times are the wiki's, and the times from the Sepulchre on are partly guesses. */
	private static final Object[][] LAPS = {
		{"Gnome Stronghold", 38, 10, 10, 6.5, 10, 6.5, 10, 57.5},
		{"Draynor", 43.2, 5, 8, 7, 7, 10, 4, 79},
		{"Al Kharid", 64.2, 12, 36, 48, 48, 12, 6, 18, 36},
		{"Agility Pyramid", 138, 12, 8, 52, 56.4, 12, 22, 56.4, 52, 8, 22, 56.4, 12, 22, 52, 56.4, 8, 22, 12, 52, 8, 22, 56.4, 12, 8, 22, 1000},
		{"Varrock", 70, 13.5, 23, 19, 28, 10, 24.5, 4.5, 3.5, 143.7},
		{"Penguin", 65, 55, 80, 40, 40, 40, 40, 180, 65},
		{"Barbarian Outpost", 32, 22, 13.7, 8.2, 22, 13.7, 13.7, 60},
		{"Canifis", 45, 10, 8, 8, 10, 8, 10, 11, 175},
		{"Shayzien basic", 51, 5.5, 8, 9, 7, 9, 9, 106},
		{"Shayzien advanced", 60, 5.5, 8, 9, 23, 18, 21, 23, 400},
		{"Ape Atoll", 38, 40, 40, 40, 60, 100, 300},
		{"Colossal Wyrm basic", 71.4, 37.2, 37.2, 37.2, 37.2, 37.2, 37.2, 37.2, 341.2},
		{"Falador", 60, 11, 22, 61, 27, 26, 61, 53, 30, 14, 13, 13, 14, 241},
		{"Wilderness", 45, 12.5, 20, 20, 20, 498.9},
		{"Werewolf", 38, 10, 10, 10, 10, 10, 60, 15, 25, 200, 380},
		{"Seers' Village", 45, 45, 20, 20, 35, 15, 435},
		{"Pollnivneach", 60.6, 10, 45, 65, 35, 75, 5, 55, 60, 666},
		{"Rellekka", 51, 20, 30, 40, 85, 25, 105, 615},
		{"Prifddinas", 74, 11.5, 30.7, 28.1, 23, 11.5, 25.6, 30.7, 25.6, 30.7, 30.7, 1037.1},
		{"Ardougne", 45.6, 43, 65, 50, 21, 28, 57, 625},
		{"Hallowed Sepulchre", 428, 575, 925, 1600, 2875, 5725},
		{"Mahogany Homes", 180, 240, 112, 112, 240, 112, 112, 240, 112, 2750},
		{"Hunters' Rumours", 420, 200, 200, 200, 200, 200, 200, 200, 200, 5000},
		{"Sailing trial", 108, 35, 35, 35, 35, 35, 35, 385},
		{"Slayer, abyssal demons", 180, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150, 150},
		{"Slayer, Alchemical Hydra", 120, 1320},
		{"Slayer, Kraken trip", 900, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255},
		{"Slayer, Barrows", 300, 102.5, 115, 115, 115, 115, 115},
	};

	private interface Pattern
	{
		void play(Training training);
	}

	private final List<String> failed = new ArrayList<>();

	/**
	 * @param typical the most percent it may be out half of the time
	 * @param often   the most percent of the time it may be more than 25% out
	 */
	private void check(String name, double typical, double often, Pattern pattern)
	{
		final List<Double> errors = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++)
		{
			final Training training = new Training(seed);
			pattern.play(training);
			errors.addAll(training.play());
		}
		Collections.sort(errors);
		final double half = errors.get(errors.size() / 2);
		final double over = 100.0 * errors.stream().filter(e -> e > 25).count() / errors.size();
		final String result = String.format("%s: %.0f%% out, over 25%% out %.0f%% of the time", name, half, over);
		System.out.println(result);
		if (half > typical || over > often)
		{
			failed.add(result + String.format(", where %.0f and %.0f are allowed", typical, often));
		}
	}

	private void done()
	{
		assertTrue(String.join("\n", failed), failed.isEmpty());
	}

	@Test
	public void oneMethod()
	{
		check("steady", 5, 3, t -> t.expect(15, 60_000).steady(240, 60_000));
		check("banking", 3, 0, t -> inventories(t, 180, 27, 1.8, 70, 12, 30));
		check("slow inventory and a long walk", 4, 0, t -> inventories(t, 180, 27, 5, 100, 90, 150));
		check("trips of 20 minutes, 7 away", 8, 4, t ->
		{
			t.expect(60, 60_000 * 20 / 27.0);
			for (int i = 0; i < 9; i++)
			{
				t.steady(t.between(16, 24), 60_000).pause(t.between(5.6, 8.4));
			}
		});
		check("trips of 12 minutes, 6 away", 8, 3, t ->
		{
			t.expect(60, 40_000);
			for (int i = 0; i < 13; i++)
			{
				t.steady(t.between(9.6, 14.4), 60_000).pause(t.between(4.8, 7.2));
			}
		});
		check("a drop every 7 minutes", 3, 0, t -> t.expect(60, 20_000).lumps(240, 7, 0.1, 20_000));
		check("a drop every 9 minutes", 5, 0, t -> t.expect(60, 20_000).lumps(240, 9, 0.1, 20_000));
		check("a drop every 1 to 4 minutes", 7, 2, t -> t.expect(30, 6_000).lumps(240, 2.5, 0.6, 6_000));
		check("a drop every 2 to 8 minutes", 12, 15, t -> t.expect(60, 1_000).lumps(360, 5, 0.6, 1_000));
		check("750 XP/hr", 7, 3, t -> t.expect(30, 750).steady(240, 750));
		check("speeding up from 40K to 60K", 12, 5, t ->
		{
			t.expect(60, s -> 40_000 + 20_000 * s / (4 * HOUR));
			for (int i = 0; i < 16; i++)
			{
				t.steady(15, 40_000 + i * 20_000 / 15.0);
			}
		});
		done();
	}

	private static void inventories(Training t, double minutes, int actions, double each, double xp, double bankLow, double bankHigh)
	{
		final double round = actions * each * 1.025 + (bankLow + bankHigh) / 2;
		t.expect(t.clock == 0 ? 10 : 15, actions * xp * HOUR / round).inventories(minutes, actions, each, xp, bankLow, bankHigh);
	}

	@Test
	public void anotherMethod()
	{
		check("20K to 60K", 8, 15, t -> t.steady(60, 20_000).expect(1, 60_000).steady(60, 60_000));
		check("60K to 20K", 8, 15, t -> t.steady(60, 60_000).expect(1, 20_000).steady(60, 20_000));
		check("40K to 60K", 10, 25, t -> t.steady(60, 40_000).expect(1, 60_000).steady(60, 60_000));
		check("10 hours at 20K, then 60K", 8, 15, t -> t.steady(600, 20_000).expect(1, 60_000).steady(60, 60_000));
		check("two changes", 8, 15, t -> t.steady(50, 20_000).steady(40, 45_000).expect(1, 30_000).steady(150, 30_000));
		check("60K to a drop every 7 minutes", 5, 12, t -> t.steady(60, 60_000).expect(15, 20_000).lumps(180, 7, 0.1, 20_000));
		check("a drop every 8 minutes to 60K", 10, 20, t -> t.lumps(120, 8, 0.1, 20_000).expect(1, 60_000).steady(120, 60_000));
		check("banking takes longer", 5, 5, t ->
		{
			t.inventories(120, 44, 1.8, 70, 18, 22);
			inventories(t, 180, 44, 1.8, 70, 72, 88);
		});
		check("banking takes much longer", 5, 12, t ->
		{
			t.inventories(120, 44, 1.8, 70, 27, 33);
			inventories(t, 180, 44, 1.8, 70, 162, 198);
		});
		check("banking is quicker", 5, 5, t ->
		{
			t.inventories(120, 44, 1.8, 70, 72, 88);
			inventories(t, 180, 44, 1.8, 70, 18, 22);
		});
		done();
	}

	@Test
	public void oneUpgradeAfterAnother()
	{
		check("30K, 50K, 80K and then 130K", 10, 25, t -> t.steady(60, 30_000).steady(50, 50_000).steady(40, 80_000).expect(1, 130_000).steady(60, 130_000));
		done();
	}

	@Test
	public void oneOddMinuteIsNotAChange()
	{
		final RecentRate rate = new RecentRate();
		for (int i = 0; i <= 60; i++)
		{
			rate.add(803, i * 60_000);
		}
		rate.add(1, 61 * 60_000);
		assertEquals(803 * 60 / 61 * 60, rate.getXp() * 3600.0 / rate.getSeconds(), 100);
	}

	@Test
	public void keepsSwapping()
	{
		check("60K and 20K, 20 minutes each", 8, 5, t ->
		{
			t.expect(60, 40_000);
			for (int i = 0; i < 8; i++)
			{
				t.steady(20, 60_000).steady(20, 20_000);
			}
		});
		done();
	}

	@Test
	public void breaks()
	{
		check("half an hour off", 18, 10, t -> t.steady(60, 60_000).pause(30).expect(0, 60_000).steady(60, 60_000));
		// RuneLite logs you out after 5 minutes, which pauses it
		for (int between : new int[]{5, 10, 15})
		{
			check("two breaks of 5 minutes, " + between + " apart", 15, 5, t -> t.steady(60, 60_000).pause(5).steady(between, 60_000).pause(5).expect(1, 60_000).steady(60, 60_000));
		}
		check("half an hour off, then another method", 12, 40, t -> t.steady(60, 20_000).pause(25).expect(3, 60_000).steady(60, 60_000));
		check("logging out overnight", 8, 12, t -> t.steady(120, 30_000).logOut(660).expect(1, 60_000).steady(120, 60_000));
		check("short sessions", 6, 3, t ->
		{
			t.expect(30, 45_000);
			for (int i = 0; i < 8; i++)
			{
				t.steady(t.between(15, 30), 45_000).logOut(t.between(120, 1200));
			}
		});
		check("logging out every few minutes", 6, 3, t ->
		{
			t.expect(30, 40_000);
			for (int i = 0; i < 50; i++)
			{
				t.steady(t.between(2, 6), 40_000).logOut(t.between(0.2, 1.5));
			}
		});
		done();
	}

	/** One to four breaks of 5 to 30 minutes at random spots, against the average since the last reset that 1.1.0 and RuneLite show. */
	@Test
	public void breaksAreNoWorseThanAWholeSession()
	{
		int minutes = 0;
		int worse = 0;
		double ours = 0;
		double whole = 0;
		for (int seed = 0; seed < 300; seed++)
		{
			final Training t = new Training(seed);
			final double perHour = t.between(20_000, 80_000);
			t.steady(t.between(15, 90), perHour);
			final double back = t.clock;
			for (int breaks = 1 + t.random.nextInt(4); breaks > 0; breaks--)
			{
				t.pause(t.random.nextBoolean() ? 5 : t.between(5, 30)).steady(breaks == 1 ? 90 : t.between(3, 33), perHour);
			}
			final RecentRate rate = new RecentRate();
			double total = 0;
			double next = back + MINUTE;
			for (double[] drop : t.drops)
			{
				rate.add((int) Math.round(drop[1]), Math.round(drop[0] * 1000));
				total += drop[1];
				if (drop[0] > next)
				{
					next = drop[0] + MINUTE;
					final double our = Math.abs(perHour * rate.getSeconds() / HOUR / rate.getXp() - 1);
					final double old = Math.abs(perHour * drop[0] / HOUR / total - 1);
					minutes++;
					ours += our;
					whole += old;
					worse += our > old + 0.1 ? 1 : 0;
				}
			}
		}
		final String result = String.format("ours %.0f%% out, whole session %.0f%%, clearly worse %.1f%% of the time", 100 * ours / minutes, 100 * whole / minutes, 100.0 * worse / minutes);
		System.out.println(result);
		assertTrue(result, ours < 0.8 * whole && worse < 0.03 * minutes);
	}

	@Test
	public void lampsAndQuests()
	{
		for (double[] c : new double[][]{{60_000, 50_000}, {20_000, 15_000}, {60_000, 300_000}})
		{
			check(String.format("%.0f XP at %.0f/hr", c[1], c[0]), 6, 3, t -> t.lamp(120, c[1]).steady(121, c[0]).expect(0, c[0]).steady(120, c[0]));
		}
		check("a lamp and then a bigger quest", 7, 5, t -> t.lamp(120, 20_000).lamp(200, 300_000).steady(121, 40_000).expect(0, 40_000).steady(180, 40_000));
		check("a lamp between drops 7 minutes apart", 6, 5, t -> t.lamp(120, 20_000).lumps(121, 7, 0.1, 20_000).expect(0, 20_000).lumps(120, 7, 0.1, 20_000));
		for (int after : new int[]{1, 5, 10, 20})
		{
			check("a lamp " + after + " minutes after 20K to 60K", 8, 15,
				t -> t.lamp(60 + after, 40_000).steady(60, 20_000).steady(after + 1, 60_000).expect(0, 60_000).steady(120 - after, 60_000));
			check("a lamp " + after + " minutes after 60K to 20K", 8, 15,
				t -> t.lamp(60 + after, 20_000).steady(60, 60_000).steady(after + 1, 20_000).expect(0, 20_000).steady(120 - after, 20_000));
		}
		done();
	}

	/** Legends' Quest gives four of 30,000 at once. */
	@Test
	public void theLampsOfOneQuestAreAllLeftOut()
	{
		check("four lamps of 30,000", 6, 3, t -> t.lamp(30, 30_000).lamp(30.05, 30_000).lamp(30.1, 30_000).lamp(30.15, 30_000)
			.steady(31, 50_000).expect(0, 50_000).steady(90, 50_000));
		check("two lamps of 10,000 a minute apart", 6, 3, t -> t.lamp(30, 10_000).lamp(31, 10_000).steady(32, 30_000).expect(0, 30_000).steady(90, 30_000));
		done();
	}

	@Test
	public void smallLampsAreLeftOut()
	{
		check("7,500 XP at 50,000/hr", 6, 3, t -> t.lamp(30, 7500).steady(31, 50_000).expect(0, 50_000).steady(90, 50_000));
		check("15,000 XP just after 50K to 100K", 8, 10, t -> t.lamp(66, 15_000).steady(60, 50_000).steady(7, 100_000).expect(0, 100_000).steady(60, 100_000));
		done();
	}

	/** Some methods only give XP once in a while, and that isn't a lamp. */
	@Test
	public void bigDropsFromSlowMethodsCount()
	{
		check("60K, then a drop every 7 minutes at 20K", 6, 8, t -> t.steady(60, 60_000).expect(30, 20_000).lumps(180, 7, 0.1, 20_000));
		check("60K, then a drop every 3 minutes at 60K", 6, 3, t -> t.steady(60, 60_000).expect(0, 60_000).lumps(180, 3, 0.2, 60_000));
		check("small kills, then a boss every 2 minutes", 8, 10, t -> t.steady(60, 15_000).expect(10, 42_000).lumps(180, 2, 0.2, 42_000));
		check("40 times as much a drop", 6, 5, t -> t.steady(60, 15_000).expect(5, 600_000).steady(60, 600_000));
		check("rewards of two sizes in turn", 12, 15, t ->
		{
			for (int i = 1; i < 30; i++)
			{
				t.lamp(10 * i, i % 2 == 0 ? 20_000 : 8000);
			}
			t.expect(60, 40_000 + 84_000).steady(300, 40_000);
		});
		done();
	}

	private static void guardians(Training t, double minutes, int level)
	{
		for (final double end = t.clock + minutes * MINUTE; t.clock < end; )
		{
			for (int trip = 0; trip < 8; trip++)
			{
				t.pause(t.between(0.9, 1.1)).drop(25 * 8);
				for (int stone = 0; stone < 25; stone++)
				{
					t.clock += 0.36;
					t.drop(5);
				}
			}
			t.pause(0.8).drop(level * 45);
		}
	}

	private static void laps(Training t, double minutes, Object[] method)
	{
		final int drops = method.length - 2;
		for (final double end = t.clock + minutes * MINUTE; t.clock < end; )
		{
			for (int i = 2; i < method.length; i++)
			{
				t.clock += seconds(method) / drops * t.between(0.8, 1.2);
				t.drop(((Number) method[i]).doubleValue());
			}
		}
	}

	private static double seconds(Object[] method)
	{
		return ((Number) method[1]).doubleValue();
	}

	@Test
	public void realMethods()
	{
		for (Object[] method : LAPS)
		{
			final double perHour = Arrays.stream(method).skip(2).mapToDouble(xp -> Math.round(((Number) xp).doubleValue())).sum() * HOUR / seconds(method);
			final double wait = Math.max(10, 4 * seconds(method) / MINUTE);
			check(method[0] + "", 8, 5, t -> laps(t.expect(wait, perHour), 120, method));
			for (double before : new double[]{0.3, 0.6, 2})
			{
				check(method[0] + " after " + before + " times the XP/hr", 8, 10, t -> laps(t.steady(60, before * perHour).expect(wait, perHour), 120, method));
			}
		}
		done();
	}

	/** Most of the XP comes at the end of a lap or round, and the next one is less than 2 minutes later. */
	@Test
	public void bigDropsAtTheEndOfAShortRoundCount()
	{
		// The wiki's XP and lap times
		final double prifddinas = (10 * 24.8 + 1037.1) * HOUR / 74;
		check("Prifddinas", 5, 3, t -> t.expect(10, prifddinas).rounds(120, 10, 5.5, 7.7, 24.8, 1037.1, 2, 4));
		check("Wilderness course", 5, 3, t -> t.expect(10, (4 * 18.1 + 498.9) * HOUR / 45).rounds(120, 4, 8, 10, 18.1, 498.9, 3, 5));
		check("Wilderness course after some shortcuts", 5, 3, t ->
			t.lumps(12, 1, 0.3, 600).expect(10, (4 * 18.1 + 498.9) * HOUR / 45).rounds(120, 4, 8, 10, 18.1, 498.9, 3, 5));
		check("another course, then Prifddinas", 8, 8, t -> t.inventories(60, 9, 4, 80, 4, 6).expect(8, prifddinas).rounds(120, 10, 5.5, 7.7, 24.8, 1037.1, 2, 4));
		for (int seconds : new int[]{30, 60, 90, 120, 150, 180, 240})
		{
			final double each = (seconds - 10) / 15.0;
			for (int reward : new int[]{400, 1500, 8000})
			{
				check(reward + " XP every " + seconds + " seconds", 6, 5, t -> t.expect(15, (15 * 10 + reward) * (double) HOUR / seconds)
					.rounds(180, 15, 0.9 * each, 1.1 * each, 10, reward, 4, 6));
			}
		}
		done();
	}

	/** Four drops of XP every 50 minutes. The waiting is part of it, so all of it counts. */
	@Test
	public void birdHouseRuns()
	{
		check("bird houses", 35, 60, t ->
		{
			t.expect(120, 4 * 1020 * HOUR / (52.0 * MINUTE));
			for (int i = 0; i < 10; i++)
			{
				t.lumps(1.9, 0.5, 0.1, 1020 * 120).pause(50);
			}
		});
		check("a break is still only 10 minutes", 22, 30, t -> t.steady(60, 60_000).pause(50).steady(60, 60_000).pause(50).expect(0, 60_000).steady(60, 60_000));
		done();
	}

	@Test
	public void aLampWhileNotTrainingTakesNoTime()
	{
		final RecentRate rate = new RecentRate();
		for (int i = 0; i <= 60; i++)
		{
			rate.add(100, i * 10_000);
		}
		rate.add(50_000, 5_000_000);
		assertEquals(6000, rate.getXp());
		assertEquals(600, rate.getSeconds());
	}

	/** The second one makes both count. An average that starts between them would have all that XP in a short time. */
	@Test
	public void twoLampsNeverLookLikeAFastMethod()
	{
		for (int seed = 0; seed < SEEDS; seed++)
		{
			final Training training = new Training(seed).lamp(120, 20_000).lamp(200, 20_000).steady(300, 20_000);
			assertTrue(training.highest() + "", training.highest() < 3 * 20_000);
		}
	}

	@Test
	public void bigRewardsThatKeepComing()
	{
		// 83 hits of about 4 XP and a sword worth 9,000, in about 4 minutes
		final double foundry = (83 * 4 + 9000) * HOUR / (83 * 2.4 + 5 + 37.5);
		check("Giants' Foundry", 6, 3, t -> t.expect(15, foundry).foundry(180));
		check("Giants' Foundry after a slower method", 8, 8, t -> t.steady(60, foundry / 3).expect(15, foundry).foundry(180));
		// Swords an hour and XP a sword for each tier of metal
		for (int[] tier : new int[][]{{20, 2400}, {17, 5000}, {15, 9000}, {13, 15_000}, {12, 23_000}})
		{
			final double hits = (HOUR / (double) tier[0] - 35) / 83;
			check("a sword of " + tier[1], 7, 5, t -> t.expect(15, tier[0] * (83 * 4 + tier[1])).rounds(180, 83, 0.8 * hits, 1.2 * hits, 4, tier[1], 25, 35));
		}
		// Runecraft level x 45 at the end of 10 minutes, and 5 a stone
		for (int level : new int[]{27, 60, 99})
		{
			check("Guardians of the Rift at " + level, 7, 5, t -> guardians(t.steady(1, 10).expect(25, (8 * (25 * 5 + 25 * 8) + level * 45) * 6), 180, level));
			check("Guardians of the Rift at " + level + " after another method", 12, 10,
				t -> guardians(t.steady(60, 50_000).expect(25, (8 * (25 * 5 + 25 * 8) + level * 45) * 6), 180, level));
			// 100 x and 3 x the Firemaking level
			check("Wintertodt at " + level, 5, 3, t -> t.expect(15, (53 * 3 + 100) * level * HOUR / (53 * 4.5 + 5 + 50)).rounds(180, 53, 4, 5, level * 3, level * 100, 40, 60));
		}
		// No reward at the end, but a crate gives ten times as much as a fish
		check("Tempoross", 5, 3, t ->
		{
			t.expect(15, 17 * (10 + 100) * HOUR / (17 * 7.2));
			for (int trip = 0; trip < 80; trip++)
			{
				t.lumps(17 * 6 / 60.0 - 0.01, 0.1, 0.1, 6000).lumps(17 * 1.2 / 60 - 0.01, 0.02, 0.1, 300_000);
			}
		});
		check("Wintertodt", 5, 3, t -> t.expect(15, (50 * 240 + 8000) * HOUR / (50 * 4.5 + 5 + 55)).rounds(180, 50, 3, 6, 240, 8000, 45, 65));
		check("Jubbly Jive", 6, 3, t -> t.expect(15, (34 * 58 + 6200) * HOUR / (34 * 9 + 5 + 40)).rounds(180, 34, 7, 11, 58, 6200, 20, 60));
		check("30 minutes of XP every 20 minutes", 25, 40, t ->
		{
			for (int i = 1; i < 18; i++)
			{
				t.lamp(20 * i, 20_000);
			}
			t.expect(60, 40_000 * 2.5).steady(360, 40_000);
		});
		done();
	}

	/** Any lap that keeps coming back is a method, however its XP is spread. */
	@Test
	public void everyRepeatingLapCounts()
	{
		final List<String> wrong = new ArrayList<>();
		for (int seed = 0; seed < 2000; seed++)
		{
			final Training t = new Training(seed);
			final Object[] lap = new Object[2 + 1 + t.random.nextInt(30)];
			lap[0] = "lap " + seed;
			lap[1] = 20 * Math.pow(30, t.random.nextDouble());
			double total = 0;
			for (int i = 2; i < lap.length; i++)
			{
				lap[i] = (double) Math.round(10 * Math.pow(10, Math.abs(t.random.nextGaussian())));
				total += (double) lap[i];
			}
			final double perHour = total * HOUR / seconds(lap);
			if (t.random.nextBoolean())
			{
				t.steady(60, perHour * Math.pow(10, t.random.nextGaussian() / 2));
			}
			laps(t.expect(Math.max(20, 5 * seconds(lap) / MINUTE), perHour), 150, lap);
			final List<Double> errors = t.play();
			final double often = errors.stream().filter(e -> e > 25).count() * 100.0 / errors.size();
			if (often > 25)
			{
				wrong.add(String.format("%.0f%% of the time: %s", often, Arrays.toString(lap)));
			}
		}
		assertTrue(wrong.size() + " " + String.join("\n", wrong), wrong.size() < 8);
	}

	@Test
	public void comesBackTheSame()
	{
		restart("Giants' Foundry after a slower method", t -> t.steady(60, 40_000).foundry(180));
		restart("40 times as fast", t -> t.steady(60, 15_000).steady(60, 600_000));
		restart("a lamp every 40 minutes", t -> t.lamp(40, 20_000).lamp(80, 20_000).lamp(120, 20_000).steady(165, 20_000));
		restart("bird houses", t ->
		{
			for (int i = 0; i < 8; i++)
			{
				t.lumps(1.9, 0.5, 0.1, 1020 * 120).pause(50);
			}
		});
		restart("Prifddinas", t -> t.rounds(120, 10, 5.5, 7.7, 24.8, 1037.1, 2, 4));
		restart("lamps of one quest", t -> t.lamp(30, 30_000).lamp(30.05, 30_000).lamp(30.1, 30_000).steady(120, 50_000));
		restart("banking", t -> t.inventories(180, 44, 1.8, 70, 27, 33));
		restart("60K and 20K", t -> t.steady(60, 60_000).steady(30, 20_000).steady(30, 60_000).steady(30, 20_000).steady(30, 60_000));
		restart("short breaks", t -> t.inventories(20, 27, 1.8, 70, 12, 30).pause(4).inventories(20, 27, 1.8, 70, 12, 30).pause(9).inventories(40, 27, 1.8, 70, 12, 30));
	}

	/** Restarts every 7 minutes, against never. */
	private static void restart(String name, Pattern pattern)
	{
		final Training training = new Training(3);
		pattern.play(training);
		training.drops.addAll(training.lamps);
		training.drops.sort(Comparator.comparingDouble(d -> d[0]));
		final RecentRate never = new RecentRate();
		RecentRate often = new RecentRate();
		double next = 7 * MINUTE;
		for (double[] drop : training.drops)
		{
			final int xp = (int) Math.round(drop[1]);
			final long time = Math.round(drop[0] * 1000);
			never.add(xp, time);
			often.add(xp, time);
			if (drop[0] > next)
			{
				next += 7 * MINUTE;
				final int[] saved = often.save();
				often = new RecentRate();
				often.restore(saved, time);
				assertArrayEquals(name, saved, often.save());
			}
			assertEquals(name, never.isReady(), often.isReady());
			if (never.isReady())
			{
				final double expected = never.getXp() / (double) never.getSeconds();
				assertEquals(name + " after " + drop[0] / MINUTE + " minutes", expected, often.getXp() / (double) often.getSeconds(), 0.1 * expected);
			}
		}
	}

	@Test
	public void savesNoMoreThanThreeHours()
	{
		final RecentRate rate = new RecentRate();
		new Training(1).steady(1200, 60_000).drops.forEach(d -> rate.add((int) d[1], Math.round(d[0] * 1000)));
		assertTrue("" + rate.save().length, rate.save().length <= 7 * 182);
	}

	@Test
	public void damagedSavesStartOver()
	{
		for (int[] saved : new int[][]{null, {}, {60, 60, 1000, 5}, {60, 60, -1000, 5, 0, 0}})
		{
			final RecentRate rate = new RecentRate();
			rate.restore(saved, 0);
			assertFalse(rate.isReady());
			rate.add(100, 0);
			rate.add(100, 90_000);
			assertTrue(rate.isReady());
			assertEquals(100, rate.getXp());
		}
	}
}
