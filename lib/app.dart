import 'dart:convert';
import 'dart:io';

import 'package:file_picker/file_picker.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:path_provider/path_provider.dart';
import 'package:video_player/video_player.dart';

class ConerZoneApp extends StatelessWidget {
  const ConerZoneApp({super.key});

  @override
  Widget build(BuildContext context) {
    const gold = Color(0xFFE4B95F);
    return MaterialApp(
      title: 'ConerZone Movie Recap Studio',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        brightness: Brightness.dark,
        scaffoldBackgroundColor: const Color(0xFF101114),
        colorScheme: ColorScheme.fromSeed(
          seedColor: gold,
          brightness: Brightness.dark,
          surface: const Color(0xFF1A1C21),
        ),
        useMaterial3: true,
      ),
      home: const StudioHomePage(),
    );
  }
}

class _MovieProject {
  const _MovieProject({required this.name, required this.path});

  final String name;
  final String path;

  Map<String, String> toJson() => {'name': name, 'path': path};

  factory _MovieProject.fromJson(Map<String, dynamic> json) {
    return _MovieProject(
      name: json['name'] as String,
      path: json['path'] as String,
    );
  }
}

class StudioHomePage extends StatefulWidget {
  const StudioHomePage({super.key});

  @override
  State<StudioHomePage> createState() => _StudioHomePageState();
}

class _StudioHomePageState extends State<StudioHomePage> {
  static const _storageKey = 'conerzone_movie_projects';
  static const _geminiApiKeyStorageKey = 'conerzone_gemini_api_key';
  static const FlutterSecureStorage _secureStorage = FlutterSecureStorage();
  final List<_MovieProject> _projects = [];
  VideoPlayerController? _player;
  String? _selectedPath;
  String? _selectedName;
  bool _loading = true;
  bool _picking = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadProjects();
  }

  Future<void> _loadProjects() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final saved = prefs.getStringList(_storageKey) ?? [];
      for (final item in saved) {
        final project = _MovieProject.fromJson(
          jsonDecode(item) as Map<String, dynamic>,
        );
        if (File(project.path).existsSync()) _projects.add(project);
      }
    } catch (_) {
      _error = 'သိမ်းထားသော Project များကို ဖတ်မရပါ။';
    }
    if (mounted) setState(() => _loading = false);
  }

  Future<void> _saveProjects() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setStringList(
      _storageKey,
      _projects.map((p) => jsonEncode(p.toJson())).toList(),
    );
  }

  Future<void> _pickMovie() async {
    if (_picking) return;
    setState(() {
      _picking = true;
      _error = null;
    });
    try {
      final result = await FilePicker.platform.pickFiles(
        type: FileType.video,
        allowMultiple: false,
      );
      if (result == null || result.files.isEmpty) return;
      final file = result.files.single;
      final path = file.path;
      if (path == null || !File(path).existsSync()) {
        setState(() => _error = 'ရွေးချယ်ထားသော Video ဖိုင်ကို ဖွင့်မရပါ။');
        return;
      }

      // Copy the selected movie into app-owned storage so its path remains
      // available after the picker cache is cleaned by Android.
      final appDirectory = await getApplicationDocumentsDirectory();
      final movieDirectory = Directory('${appDirectory.path}/movies');
      await movieDirectory.create(recursive: true);
      final safeName = '${DateTime.now().millisecondsSinceEpoch}_${file.name}';
      final savedFile = await File(path).copy('${movieDirectory.path}/$safeName');
      final project = _MovieProject(name: file.name, path: savedFile.path);
      _projects.removeWhere((p) => p.path == savedFile.path);
      _projects.insert(0, project);
      await _saveProjects();
      await _openProject(project);
    } catch (e) {
      if (mounted) {
        setState(() => _error = 'Video ရွေးချယ်ရာတွင် ပြဿနာရှိသည်: $e');
      }
    } finally {
      if (mounted) setState(() => _picking = false);
    }
  }

  Future<void> _openProject(_MovieProject project) async {
    final oldPlayer = _player;
    setState(() {
      _player = null;
      _selectedPath = project.path;
      _selectedName = project.name;
      _error = null;
    });
    await oldPlayer?.dispose();

    try {
      final controller = VideoPlayerController.file(File(project.path));
      await controller.initialize();
      await controller.setLooping(false);
      if (!mounted) {
        await controller.dispose();
        return;
      }
      setState(() => _player = controller);
    } catch (e) {
      if (mounted) {
        setState(() => _error =
            'ဒီ Video ကို ဖွင့်မရပါ။ ဖိုင်အမျိုးအစား သို့မဟုတ် Codec ကို စစ်ဆေးပါ။');
      }
    }
  }

  Future<void> _removeProject(_MovieProject project) async {
    _projects.removeWhere((p) => p.path == project.path);
    if (_selectedPath == project.path) {
      final oldPlayer = _player;
      setState(() {
        _player = null;
        _selectedPath = null;
        _selectedName = null;
      });
      await oldPlayer?.dispose();
    }
    await _saveProjects();
    if (mounted) setState(() {});
  }

  @override
  void dispose() {
    _player?.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        leadingWidth: 58,
        leading: Padding(
          padding: const EdgeInsets.all(9),
          child: Image.asset('Conerzonelogo.png', fit: BoxFit.contain),
        ),
        title: const Text('ConerZone',
            style: TextStyle(fontWeight: FontWeight.bold)),
        actions: [
          IconButton(
            tooltip: 'Settings',
            onPressed: _showSettings,
            icon: const Icon(Icons.settings_outlined),
          ),
        ],
      ),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(18, 12, 18, 28),
          children: [
            Center(
              child: Image.asset('Conerzonelogo.png',
                  width: 82, height: 82, fit: BoxFit.contain),
            ),
            const SizedBox(height: 14),
            const Text('Movie Recap Studio',
                style: TextStyle(fontSize: 25, fontWeight: FontWeight.bold)),
            const SizedBox(height: 6),
            Text('သင့်ရဲ့ Movie Recap ဖန်တီးရေး Studio',
                style: TextStyle(color: Colors.white.withValues(alpha: .65))),
            const SizedBox(height: 22),
            _buildImportCard(),
            if (_error != null) ...[
              const SizedBox(height: 12),
              _errorMessage(_error!),
            ],
            if (_selectedPath != null) ...[
              const SizedBox(height: 22),
              _sectionTitle('Video Preview'),
              const SizedBox(height: 10),
              _buildPlayer(),
            ],
            const SizedBox(height: 24),
            Row(
              children: [
                Expanded(child: _sectionTitle('Recent Projects')),
                Text('${_projects.length}',
                    style: const TextStyle(color: Color(0xFFE4B95F))),
              ],
            ),
            const SizedBox(height: 10),
            if (_loading)
              const Center(
                  child: Padding(
                padding: EdgeInsets.all(22),
                child: CircularProgressIndicator(),
              ))
            else if (_projects.isEmpty)
              _emptyProjects()
            else
              ..._projects.map(_projectTile),
            const SizedBox(height: 22),
            _comingSoonCard(),
          ],
        ),
      ),
    );
  }

  Widget _buildImportCard() {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: const Color(0xFF1A1C21),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: const Color(0xFFE4B95F).withValues(alpha: .35)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Icon(Icons.video_library_outlined,
              size: 34, color: Color(0xFFE4B95F)),
          const SizedBox(height: 12),
          const Text('Movie Video ထည့်သွင်းပါ',
              style: TextStyle(fontSize: 18, fontWeight: FontWeight.w600)),
          const SizedBox(height: 6),
          Text('ဖုန်းထဲရှိ Video ဖိုင်ကို ရွေးချယ်ပြီး Preview ကြည့်နိုင်ပါပြီ။',
              style: TextStyle(
                  height: 1.45, color: Colors.white.withValues(alpha: .65))),
          const SizedBox(height: 16),
          SizedBox(
            width: double.infinity,
            child: FilledButton.icon(
              onPressed: _picking ? null : _pickMovie,
              icon: _picking
                  ? const SizedBox(
                      width: 18,
                      height: 18,
                      child: CircularProgressIndicator(strokeWidth: 2))
                  : const Icon(Icons.add),
              label: Text(_picking ? 'ရွေးချယ်နေသည်...' : 'Choose Movie Video'),
            ),
          ),
          const SizedBox(height: 8),
          Text('လက်ရှိအဆင့်တွင် MP4 နှင့် ဖုန်းကဖွင့်နိုင်သော Video များကို စမ်းသုံးပါ။',
              style: TextStyle(fontSize: 12, color: Colors.white.withValues(alpha: .5))),
        ],
      ),
    );
  }

  Widget _buildPlayer() {
    final controller = _player;
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: const Color(0xFF1A1C21),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(_selectedName ?? '',
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: const TextStyle(fontWeight: FontWeight.w600)),
          const SizedBox(height: 10),
          AspectRatio(
            aspectRatio: controller != null && controller.value.isInitialized
                ? controller.value.aspectRatio
                : 16 / 9,
            child: ClipRRect(
              borderRadius: BorderRadius.circular(10),
              child: controller != null && controller.value.isInitialized
                  ? VideoPlayer(controller)
                  : const ColoredBox(
                      color: Colors.black,
                      child: Center(child: CircularProgressIndicator()),
                    ),
            ),
          ),
          if (controller != null && controller.value.isInitialized) ...[
            VideoProgressIndicator(controller, allowScrubbing: true),
            Row(
              children: [
                IconButton(
                  onPressed: () => setState(() {
                    controller.value.isPlaying
                        ? controller.pause()
                        : controller.play();
                  }),
                  icon: Icon(controller.value.isPlaying
                      ? Icons.pause_circle
                      : Icons.play_circle),
                  iconSize: 34,
                  color: const Color(0xFFE4B95F),
                ),
                Text(_formatDuration(controller.value.position)),
                const Spacer(),
                Text(_formatDuration(controller.value.duration)),
              ],
            ),
          ],
        ],
      ),
    );
  }

  Widget _projectTile(_MovieProject project) {
    final selected = project.path == _selectedPath;
    return Card(
      color: const Color(0xFF1A1C21),
      margin: const EdgeInsets.only(bottom: 8),
      child: ListTile(
        onTap: () => _openProject(project),
        leading: const CircleAvatar(
          backgroundColor: Color(0x332EBD85),
          child: Icon(Icons.movie_outlined, color: Color(0xFFE4B95F)),
        ),
        title: Text(project.name,
            maxLines: 1, overflow: TextOverflow.ellipsis),
        subtitle: Text(selected ? 'လက်ရှိဖွင့်ထားသည်' : 'Tap to open',
            style: TextStyle(color: Colors.white.withValues(alpha: .55))),
        trailing: IconButton(
          tooltip: 'Remove from list',
          onPressed: () => _removeProject(project),
          icon: const Icon(Icons.delete_outline),
        ),
      ),
    );
  }

  Widget _emptyProjects() {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: const Color(0xFF1A1C21),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Text('Project မရှိသေးပါ။ အပေါ်က Choose Movie Video ကိုနှိပ်ပါ။',
          style: TextStyle(color: Colors.white.withValues(alpha: .6))),
    );
  }

  Widget _comingSoonCard() {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: const Color(0xFF17191D),
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: Colors.white.withValues(alpha: .08)),
      ),
      child: const Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Next development stages',
              style: TextStyle(fontWeight: FontWeight.bold)),
          SizedBox(height: 8),
          _StageRow(label: 'Gemini AI movie analysis', done: false),
          _StageRow(label: 'Recap script generation', done: false),
          _StageRow(label: 'Voice and subtitle editor', done: false),
          _StageRow(label: 'Timeline and MP4 rendering', done: false),
        ],
      ),
    );
  }

  Widget _sectionTitle(String title) => Text(title,
      style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w700));

  Widget _errorMessage(String message) => Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: Colors.red.withValues(alpha: .12),
          borderRadius: BorderRadius.circular(12),
        ),
        child: Text(message, style: const TextStyle(color: Colors.redAccent)),
      );


  Future<void> _showSettings() async {
    final controller = TextEditingController();
    String? loadError;
    try {
      controller.text =
          await _secureStorage.read(key: _geminiApiKeyStorageKey) ?? '';
    } catch (_) {
      loadError = 'လုံခြုံသော Storage ကို ဖွင့်မရပါ။ App ကို ပြန်ဖွင့်ကြည့်ပါ။';
    }

    if (!mounted) {
      controller.dispose();
      return;
    }

    final messenger = ScaffoldMessenger.of(context);
    await showDialog<void>(
      context: context,
      builder: (dialogContext) {
        var obscureKey = true;
        var saving = false;
        String? error = loadError;

        return StatefulBuilder(
          builder: (dialogContext, setDialogState) => AlertDialog(
            title: const Text('Gemini AI Settings'),
            content: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text(
                    'Gemini API Key',
                    style: TextStyle(fontWeight: FontWeight.w600),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: controller,
                    obscureText: obscureKey,
                    autocorrect: false,
                    enableSuggestions: false,
                    decoration: InputDecoration(
                      hintText: 'Paste your Gemini API Key',
                      border: const OutlineInputBorder(),
                      suffixIcon: IconButton(
                        tooltip: obscureKey ? 'Show key' : 'Hide key',
                        onPressed: () => setDialogState(
                          () => obscureKey = !obscureKey,
                        ),
                        icon: Icon(
                          obscureKey
                              ? Icons.visibility_outlined
                              : Icons.visibility_off_outlined,
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(height: 10),
                  Text(
                    'API Key ကို ဒီဖုန်း၏ လုံခြုံသော Storage ထဲတွင် သိမ်းဆည်းမည်ဖြစ်ပြီး GitHub သို့မဟုတ် Project ဖိုင်ထဲသို့ မထည့်ပါ။',
                    style: TextStyle(
                      fontSize: 12,
                      height: 1.4,
                      color: Colors.white.withValues(alpha: .62),
                    ),
                  ),
                  if (error != null) ...[
                    const SizedBox(height: 10),
                    Text(
                      error!,
                      style: const TextStyle(color: Colors.redAccent),
                    ),
                  ],
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed:
                    saving ? null : () => Navigator.of(dialogContext).pop(),
                child: const Text('Cancel'),
              ),
              FilledButton(
                onPressed: saving
                    ? null
                    : () async {
                        final apiKey = controller.text.trim();
                        if (apiKey.isEmpty) {
                          setDialogState(
                            () => error = 'Gemini API Key ထည့်သွင်းပါ။',
                          );
                          return;
                        }

                        setDialogState(() {
                          saving = true;
                          error = null;
                        });
                        try {
                          await _secureStorage.write(
                            key: _geminiApiKeyStorageKey,
                            value: apiKey,
                          );
                          if (!mounted) return;
                          Navigator.of(dialogContext).pop();
                          messenger.showSnackBar(
                            const SnackBar(
                              content: Text(
                                'Gemini API Key ကို လုံခြုံစွာ သိမ်းဆည်းပြီးပါပြီ။',
                              ),
                            ),
                          );
                        } catch (_) {
                          setDialogState(() {
                            saving = false;
                            error =
                                'API Key သိမ်းဆည်းမရပါ။ Android Storage ကို စစ်ဆေးပါ။';
                          });
                        }
                      },
                child: saving
                    ? const SizedBox(
                        width: 18,
                        height: 18,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : const Text('Save API Key'),
              ),
            ],
          ),
        );
      },
    );
    controller.dispose();
  }

  void _showInfo(String title, String message) {
    showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(title),
        content: Text(message),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(context),
              child: const Text('OK')),
        ],
      ),
    );
  }

  String _formatDuration(Duration duration) {
    final minutes = duration.inMinutes.remainder(60).toString().padLeft(2, '0');
    final seconds = duration.inSeconds.remainder(60).toString().padLeft(2, '0');
    return '${duration.inHours > 0 ? '${duration.inHours}:' : ''}$minutes:$seconds';
  }
}

class _StageRow extends StatelessWidget {
  const _StageRow({required this.label, required this.done});
  final String label;
  final bool done;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        children: [
          Icon(done ? Icons.check_circle : Icons.radio_button_unchecked,
              size: 17, color: done ? Colors.green : Colors.white38),
          const SizedBox(width: 9),
          Expanded(
              child: Text(label,
                  style: TextStyle(color: Colors.white.withValues(alpha: .7)))),
          Text(done ? 'Done' : 'Next',
              style: TextStyle(
                  fontSize: 11,
                  color: done ? Colors.green : Colors.white38)),
        ],
      ),
    );
  }
}
