import 'package:flutter/material.dart';

class ConerZoneApp extends StatelessWidget {
  const ConerZoneApp({super.key});

  @override
  Widget build(BuildContext context) {
    const brandGold = Color(0xFFE4B95F);
    const background = Color(0xFF101114);

    return MaterialApp(
      title: 'ConerZone Movie Recap Studio',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        brightness: Brightness.dark,
        scaffoldBackgroundColor: background,
        colorScheme: ColorScheme.fromSeed(
          seedColor: brandGold,
          brightness: Brightness.dark,
          surface: const Color(0xFF1A1C21),
        ),
        useMaterial3: true,
      ),
      home: const StudioHomePage(),
    );
  }
}

class StudioHomePage extends StatelessWidget {
  const StudioHomePage({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        leadingWidth: 64,
        leading: Padding(
          padding: const EdgeInsets.all(10),
          child: Image.asset(
            'Conerzonelogo.png',
            fit: BoxFit.contain,
          ),
        ),
        title: const Text(
          'ConerZone',
          style: TextStyle(fontWeight: FontWeight.bold),
        ),
        actions: [
          IconButton(
            tooltip: 'Settings',
            onPressed: () {},
            icon: const Icon(Icons.settings_outlined),
          ),
        ],
      ),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 20),
              Center(
                child: Image.asset(
                  'Conerzonelogo.png',
                  width: 104,
                  height: 104,
                  fit: BoxFit.contain,
                ),
              ),
              const SizedBox(height: 22),
              const Text(
                'Movie Recap Studio',
                style: TextStyle(
                  fontSize: 27,
                  fontWeight: FontWeight.bold,
                ),
              ),
              const SizedBox(height: 8),
              Text(
                'AI နဲ့ Movie Recap ဖန်တီးဖို့ သင့်ရဲ့ Studio',
                style: TextStyle(
                  fontSize: 14,
                  color: Colors.white.withOpacity(0.65),
                ),
              ),
              const SizedBox(height: 28),
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(20),
                decoration: BoxDecoration(
                  color: const Color(0xFF1A1C21),
                  borderRadius: BorderRadius.circular(20),
                  border: Border.all(
                    color: const Color(0xFFE4B95F).withOpacity(0.35),
                  ),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Icon(
                      Icons.movie_creation_outlined,
                      size: 36,
                      color: Color(0xFFE4B95F),
                    ),
                    const SizedBox(height: 14),
                    const Text(
                      'ပထမဆုံး Recap Project စတင်ပါ',
                      style: TextStyle(
                        fontSize: 18,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Text(
                      'Movie တစ်ခုကို ရွေးချယ်ပြီး Recap ပြုလုပ်နိုင်ဖို့ '
                      'ဒီနေရာမှာ Project ဖန်တီးမှုကို နောက်အဆင့်မှာ ထည့်သွင်းပါမယ်။',
                      style: TextStyle(
                        height: 1.5,
                        color: Colors.white.withOpacity(0.65),
                      ),
                    ),
                    const SizedBox(height: 18),
                    SizedBox(
                      width: double.infinity,
                      child: FilledButton.icon(
                        onPressed: null,
                        icon: const Icon(Icons.add),
                        label: const Text('Create New Project'),
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 26),
              const Text(
                'Recent Projects',
                style: TextStyle(
                  fontSize: 18,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(height: 10),
              Text(
                'လောလောဆယ် Project မရှိသေးပါ။',
                style: TextStyle(
                  color: Colors.white.withValues(alpha: 0.55),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
