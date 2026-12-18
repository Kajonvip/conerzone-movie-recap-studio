import 'dart:convert';
import 'dart:io';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:path_provider/path_provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

const bg = Color(0xFF0B0D10);
const panel = Color(0xFF171B21);
const accent = Color(0xFF45D6A1);
const muted = Color(0xFF929BA7);

class ConerZoneApp extends StatelessWidget {
  const ConerZoneApp({super.key});

  @override
  Widget build(BuildContext context) => MaterialApp(
        title: 'ConerZone Movie Recap Studio',
        debugShowCheckedModeBanner: false,
        theme: ThemeData(
          brightness: Brightness.dark,
          scaffoldBackgroundColor: bg,
          colorScheme: ColorScheme.fromSeed(
            seedColor: accent,
            brightness: Brightness.dark,
            surface: panel,
          ),
          useMaterial3: true,
          appBarTheme: const AppBarTheme(
            backgroundColor: bg,
            surfaceTintColor: Colors.transparent,
          ),
        ),
        home: const StudioShell(),
      );
}

class MovieProject {
  const MovieProject({required this.name, required this.path});
  final String name;
  final String path;

  Map<String, String> toMap() => {'name': name, 'path': path};

  factory MovieProject.fromMap(Map<String, dynamic> map) => MovieProject(
        name: map['name'] as String,
        path: map['path'] as String,
      );
}

class StudioShell extends StatefulWidget {
  const StudioShell({super.key});

  @override
  State<StudioShell> createState() => _StudioShellState();
}

class _StudioShellState extends State<StudioShell> {
  static const _storageKey = 'conerzone_projects_v2';
  static const _secureStorage = FlutterSecureStorage();

  int _tab = 0;
  bool _loading = true;
  bool _importing = false;
  String? _error;
  List<MovieProject> _projects = [];

  @override
  void initState() {
    super.initState();
    _loadProjects();
  }

  Future<void> _loadProjects() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final values = prefs.getStringList(_storageKey) ?? [];
      final loaded = <MovieProject>[];
      for (final value in values) {
        final project = MovieProject.fromMap(
          jsonDecode(value) as Map<String, dynamic>,
        );
        if (await File(project.path).exists()) loaded.add(project);
      }
      if (mounted) setState(() => _projects = loaded);
    } catch (_) {
      if (mounted) setState(() => _error = 'Project စာရင်းကို ဖတ်မရပါ။');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _saveProjects() async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setStringList(
      _storageKey,
      _projects.map((p) => jsonEncode(p.toMap())).toList(),
    );
  }

  Future<void> _importMovie() async {
    if (_importing) return;
    setState(() {
      _importing = true;
      _error = null;
    });
    try {
      final result = await FilePicker.platform.pickFiles(
        type: FileType.video,
        allowMultiple: false,
      );
      if (result == null || result.files.isEmpty) return;
      final picked = result.files.single;
      final source = picked.path;
      if (source == null || !await File(source).exists()) {
        throw const FileSystemException('Selected video is unavailable');
      }
      final docs = await getApplicationDocumentsDirectory();
      final folder = Directory(docs.path + '/conerzone/movies');
      await folder.create(recursive: true);
      final safeName =
          DateTime.now().millisecondsSinceEpoch.toString() + '_' + picked.name;
      final copied = await File(source).copy(folder.path + '/' + safeName);
      final project = MovieProject(name: picked.name, path: copied.path);
      _projects = [
        project,
        ..._projects.where((item) => item.path != project.path),
      ];
      await _saveProjects();
      if (mounted) {
        setState(() {
          _tab = 1;
          _error = null;
        });
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Movie ကို Project Library ထဲသို့ ထည့်ပြီးပါပြီ။')),
        );
      }
    } catch (_) {
      if (mounted) {
        setState(() => _error = 'Video ဖိုင်ကို ထည့်သွင်းမရပါ။ နောက်တစ်ကြိမ် စမ်းကြည့်ပါ။');
      }
    } finally {
      if (mounted) setState(() => _importing = false);
    }
  }

  Future<void> _removeProject(MovieProject project) async {
    setState(() {
      _projects = _projects.where((item) => item.path != project.path).toList();
    });
    await _saveProjects();
  }

  Future<void> _showApiSettings() async {
    final controller = TextEditingController();
    String? error;
    try {
      controller.text =
          await _secureStorage.read(key: 'conerzone_gemini_api_key') ?? '';
    } catch (_) {
      error = 'Secure storage ကို ဖတ်မရပါ။';
    }
    if (!mounted) {
      controller.dispose();
      return;
    }
    await showDialog<void>(
      context: context,
      builder: (dialogContext) => _ApiKeyDialog(
        controller: controller,
        initialError: error,
        onSave: (key) => _secureStorage.write(
          key: 'conerzone_gemini_api_key',
          value: key,
        ),
      ),
    );
    controller.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final pages = [
      _HomeTab(
        importing: _importing,
        projectCount: _projects.length,
        error: _error,
        onImport: _importMovie,
        onOpenLibrary: () => setState(() => _tab = 1),
      ),
      _LibraryTab(
        loading: _loading,
        projects: _projects,
        onRemove: _removeProject,
        onImport: _importMovie,
      ),
      const _ToolsTab(),
      _SettingsTab(onOpenApiSettings: _showApiSettings),
    ];

    return Scaffold(
      appBar: AppBar(
        titleSpacing: 18,
        title: Row(
          children: [
            Image.asset('Conerzonelogo.png', width: 34, height: 34),
            const SizedBox(width: 10),
            const Text('ConerZone',
                style: TextStyle(fontWeight: FontWeight.w800)),
          ],
        ),
        actions: [
          IconButton(
            tooltip: 'Gemini settings',
            onPressed: _showApiSettings,
            icon: const Icon(Icons.tune_rounded),
          ),
          const SizedBox(width: 6),
        ],
      ),
      body: SafeArea(child: IndexedStack(index: _tab, children: pages)),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _tab,
        onDestinationSelected: (value) => setState(() => _tab = value),
        backgroundColor: panel,
        indicatorColor: accent.withValues(alpha: .16),
        destinations: const [
          NavigationDestination(
            icon: Icon(Icons.dashboard_outlined),
            selectedIcon: Icon(Icons.dashboard_rounded),
            label: 'Studio',
          ),
          NavigationDestination(
            icon: Icon(Icons.video_library_outlined),
            selectedIcon: Icon(Icons.video_library_rounded),
            label: 'Projects',
          ),
          NavigationDestination(
            icon: Icon(Icons.auto_awesome_outlined),
            selectedIcon: Icon(Icons.auto_awesome),
            label: 'Tools',
          ),
          NavigationDestination(
            icon: Icon(Icons.settings_outlined),
            selectedIcon: Icon(Icons.settings),
            label: 'Settings',
          ),
        ],
      ),
    );
  }
}

class _HomeTab extends StatelessWidget {
  const _HomeTab({
    required this.importing,
    required this.projectCount,
    required this.error,
    required this.onImport,
    required this.onOpenLibrary,
  });

  final bool importing;
  final int projectCount;
  final String? error;
  final VoidCallback onImport;
  final VoidCallback onOpenLibrary;

  @override
  Widget build(BuildContext context) => ListView(
        padding: const EdgeInsets.fromLTRB(18, 12, 18, 28),
        children: [
          const Text('Movie Recap Studio',
              style: TextStyle(fontSize: 27, fontWeight: FontWeight.w800)),
          const SizedBox(height: 6),
          const Text('Turn a movie into a story worth watching.',
              style: TextStyle(color: muted, fontSize: 14)),
          const SizedBox(height: 22),
          _CreateCard(importing: importing, onImport: onImport),
          if (error != null) ...[
            const SizedBox(height: 12),
            Text(error!, style: const TextStyle(color: Colors.redAccent)),
          ],
          const SizedBox(height: 24),
          Row(
            children: [
              const Expanded(
                child: Text('Your workspace',
                    style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700)),
              ),
              TextButton(onPressed: onOpenLibrary, child: const Text('View all')),
            ],
          ),
          const SizedBox(height: 8),
          Row(
            children: [
              Expanded(
                child: _StatCard(
                  icon: Icons.movie_creation_outlined,
                  label: 'Projects',
                  value: projectCount.toString(),
                ),
              ),
              const SizedBox(width: 10),
              const Expanded(
                child: _StatCard(
                  icon: Icons.auto_awesome,
                  label: 'AI Engine',
                  value: 'Gemini',
                ),
              ),
            ],
          ),
          const SizedBox(height: 24),
          const Text('Recap workflow',
              style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700)),
          const SizedBox(height: 12),
          const _WorkflowStep(
            number: '01',
            title: 'Import movie',
            subtitle: 'Choose a video from your phone.',
            icon: Icons.video_file_outlined,
            active: true,
          ),
          const _WorkflowStep(
            number: '02',
            title: 'Transcribe & understand',
            subtitle: 'Extract dialogue and analyze the story.',
            icon: Icons.graphic_eq_rounded,
          ),
          const _WorkflowStep(
            number: '03',
            title: 'Generate Burmese recap',
            subtitle: 'Create a narration script and voiceover.',
            icon: Icons.record_voice_over_outlined,
          ),
          const _WorkflowStep(
            number: '04',
            title: 'Edit & export',
            subtitle: 'Sync subtitles, voice and video into MP4.',
            icon: Icons.movie_filter_outlined,
            last: true,
          ),
        ],
      );
}

class _CreateCard extends StatelessWidget {
  const _CreateCard({required this.importing, required this.onImport});
  final bool importing;
  final VoidCallback onImport;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(18),
        decoration: BoxDecoration(
          gradient: const LinearGradient(
            colors: [Color(0xFF173E35), Color(0xFF17242A)],
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
          borderRadius: BorderRadius.circular(22),
          border: Border.all(color: accent.withValues(alpha: .25)),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Row(
              children: [
                Icon(Icons.movie_creation_rounded, color: accent, size: 28),
                Spacer(),
                Text('NEW PROJECT',
                    style: TextStyle(
                      color: accent,
                      fontSize: 11,
                      fontWeight: FontWeight.w800,
                      letterSpacing: 1.5,
                    )),
              ],
            ),
            const SizedBox(height: 18),
            const Text('Create a movie recap',
                style: TextStyle(fontSize: 21, fontWeight: FontWeight.w800)),
            const SizedBox(height: 7),
            const Text(
              'Import your movie and start building a recap with AI assistance.',
              style: TextStyle(color: Color(0xFFB8C7C3), height: 1.45),
            ),
            const SizedBox(height: 18),
            SizedBox(
              width: double.infinity,
              child: FilledButton.icon(
                onPressed: importing ? null : onImport,
                icon: importing
                    ? const SizedBox(
                        width: 17,
                        height: 17,
                        child: CircularProgressIndicator(strokeWidth: 2))
                    : const Icon(Icons.add_rounded),
                label: Text(importing ? 'Importing...' : 'Choose Movie Video'),
                style: FilledButton.styleFrom(
                  backgroundColor: accent,
                  foregroundColor: const Color(0xFF062019),
                  padding: const EdgeInsets.symmetric(vertical: 14),
                ),
              ),
            ),
          ],
        ),
      );
}

class _StatCard extends StatelessWidget {
  const _StatCard({required this.icon, required this.label, required this.value});
  final IconData icon;
  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(15),
        decoration: BoxDecoration(
          color: panel,
          borderRadius: BorderRadius.circular(17),
          border: Border.all(color: Colors.white.withValues(alpha: .05)),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(icon, color: accent, size: 21),
            const SizedBox(height: 13),
            Text(value,
                style: const TextStyle(fontSize: 21, fontWeight: FontWeight.w800)),
            const SizedBox(height: 3),
            Text(label, style: const TextStyle(color: muted, fontSize: 12)),
          ],
        ),
      );
}

class _WorkflowStep extends StatelessWidget {
  const _WorkflowStep({
    required this.number,
    required this.title,
    required this.subtitle,
    required this.icon,
    this.active = false,
    this.last = false,
  });

  final String number;
  final String title;
  final String subtitle;
  final IconData icon;
  final bool active;
  final bool last;

  @override
  Widget build(BuildContext context) => Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 44,
            child: Column(
              children: [
                Container(
                  width: 38,
                  height: 38,
                  decoration: BoxDecoration(
                    color: active ? accent.withValues(alpha: .15) : panel,
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(
                      color: active ? accent.withValues(alpha: .6) : Colors.white12,
                    ),
                  ),
                  child: Icon(icon, size: 19, color: active ? accent : muted),
                ),
                if (!last)
                  Container(width: 1, height: 39, color: Colors.white12),
              ],
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Padding(
              padding: const EdgeInsets.only(top: 2, bottom: 17),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('$number  $title',
                      style: const TextStyle(fontWeight: FontWeight.w700)),
                  const SizedBox(height: 4),
                  Text(subtitle,
                      style: const TextStyle(color: muted, fontSize: 12)),
                ],
              ),
            ),
          ),
        ],
      );
}

class _LibraryTab extends StatelessWidget {
  const _LibraryTab({
    required this.loading,
    required this.projects,
    required this.onRemove,
    required this.onImport,
  });

  final bool loading;
  final List<MovieProject> projects;
  final ValueChanged<MovieProject> onRemove;
  final VoidCallback onImport;

  @override
  Widget build(BuildContext context) => ListView(
        padding: const EdgeInsets.all(18),
        children: [
          const Text('My Projects',
              style: TextStyle(fontSize: 26, fontWeight: FontWeight.w800)),
          const SizedBox(height: 6),
          const Text('Your imported movies and recap projects.',
              style: TextStyle(color: muted)),
          const SizedBox(height: 18),
          FilledButton.icon(
            onPressed: onImport,
            icon: const Icon(Icons.add),
            label: const Text('Import movie'),
          ),
          const SizedBox(height: 18),
          if (loading)
            const Center(child: CircularProgressIndicator())
          else if (projects.isEmpty)
            const _EmptyState(
              icon: Icons.video_library_outlined,
              title: 'No projects yet',
              subtitle: 'Import a movie to start your first recap.',
            )
          else
            ...projects.map(
              (project) => Container(
                margin: const EdgeInsets.only(bottom: 9),
                decoration: BoxDecoration(
                    color: panel, borderRadius: BorderRadius.circular(15)),
                child: ListTile(
                  leading: const CircleAvatar(
                    backgroundColor: Color(0x263FD5A0),
                    child: Icon(Icons.movie_outlined, color: accent),
                  ),
                  title: Text(project.name,
                      maxLines: 1, overflow: TextOverflow.ellipsis),
                  subtitle: const Text('Imported video',
                      style: TextStyle(color: muted)),
                  trailing: IconButton(
                    tooltip: 'Remove project',
                    onPressed: () => onRemove(project),
                    icon: const Icon(Icons.delete_outline, color: muted),
                  ),
                ),
              ),
            ),
        ],
      );
}

class _ToolsTab extends StatelessWidget {
  const _ToolsTab();

  @override
  Widget build(BuildContext context) {
    final tools = <List<Object>>[
      [Icons.graphic_eq_rounded, 'Audio transcription', 'Speech recognition with timestamps'],
      [Icons.auto_awesome, 'AI recap writer', 'Turn the movie story into Burmese narration'],
      [Icons.record_voice_over_outlined, 'Burmese voice studio', 'Offline voice generation and controls'],
      [Icons.subtitles_outlined, 'Subtitle editor', 'Edit captions, style and timing'],
      [Icons.movie_filter_outlined, 'Video renderer', 'Combine video, voice and subtitles'],
      [Icons.image_outlined, 'Thumbnail & clips', 'Prepare cover images and short clips'],
    ];
    return ListView(
      padding: const EdgeInsets.all(18),
      children: [
        const Text('Studio Tools',
            style: TextStyle(fontSize: 26, fontWeight: FontWeight.w800)),
        const SizedBox(height: 6),
        const Text('Tools in the recap production workflow.',
            style: TextStyle(color: muted)),
        const SizedBox(height: 18),
        ...tools.map(
          (tool) => Container(
            margin: const EdgeInsets.only(bottom: 10),
            padding: const EdgeInsets.all(15),
            decoration: BoxDecoration(
                color: panel, borderRadius: BorderRadius.circular(16)),
            child: Row(
              children: [
                Container(
                  width: 43,
                  height: 43,
                  decoration: BoxDecoration(
                    color: accent.withValues(alpha: .12),
                    borderRadius: BorderRadius.circular(13),
                  ),
                  child: Icon(tool[0] as IconData, color: accent),
                ),
                const SizedBox(width: 13),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(tool[1] as String,
                          style: const TextStyle(fontWeight: FontWeight.w700)),
                      const SizedBox(height: 4),
                      Text(tool[2] as String,
                          style: const TextStyle(color: muted, fontSize: 12)),
                    ],
                  ),
                ),
                const Text('Planned',
                    style: TextStyle(color: muted, fontSize: 11)),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

class _SettingsTab extends StatelessWidget {
  const _SettingsTab({required this.onOpenApiSettings});
  final VoidCallback onOpenApiSettings;

  @override
  Widget build(BuildContext context) => ListView(
        padding: const EdgeInsets.all(18),
        children: [
          const Text('Settings',
              style: TextStyle(fontSize: 26, fontWeight: FontWeight.w800)),
          const SizedBox(height: 6),
          const Text('Configure AI services and app preferences.',
              style: TextStyle(color: muted)),
          const SizedBox(height: 20),
          _SettingsTile(
            icon: Icons.key_rounded,
            title: 'Gemini API Key',
            subtitle: 'Securely store your own API key on this device.',
            onTap: onOpenApiSettings,
          ),
          const _SettingsTile(
            icon: Icons.cloud_download_outlined,
            title: 'Offline voice model',
            subtitle: 'Nara ONNX model setup will be added in a later stage.',
          ),
          const _SettingsTile(
            icon: Icons.storage_outlined,
            title: 'Local project storage',
            subtitle: 'Movie files are stored in app-private storage.',
          ),
          const SizedBox(height: 24),
          Center(
            child: Column(
              children: [
                Image.asset('Conerzonelogo.png', width: 64, height: 64),
                const SizedBox(height: 8),
                const Text('ConerZone Movie Recap Studio',
                    style: TextStyle(fontWeight: FontWeight.w700)),
                const SizedBox(height: 3),
                const Text('Android Edition · Rebuild',
                    style: TextStyle(color: muted, fontSize: 12)),
              ],
            ),
          ),
        ],
      );
}

class _SettingsTile extends StatelessWidget {
  const _SettingsTile({
    required this.icon,
    required this.title,
    required this.subtitle,
    this.onTap,
  });

  final IconData icon;
  final String title;
  final String subtitle;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) => Container(
        margin: const EdgeInsets.only(bottom: 10),
        decoration: BoxDecoration(
            color: panel, borderRadius: BorderRadius.circular(15)),
        child: ListTile(
          onTap: onTap,
          leading: Icon(icon, color: accent),
          title: Text(title, style: const TextStyle(fontWeight: FontWeight.w700)),
          subtitle: Text(subtitle,
              style: const TextStyle(color: muted, fontSize: 12)),
          trailing: onTap == null ? null : const Icon(Icons.chevron_right),
        ),
      );
}

class _EmptyState extends StatelessWidget {
  const _EmptyState({
    required this.icon,
    required this.title,
    required this.subtitle,
  });

  final IconData icon;
  final String title;
  final String subtitle;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 54),
        child: Column(
          children: [
            Icon(icon, size: 48, color: muted),
            const SizedBox(height: 14),
            Text(title,
                style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w700)),
            const SizedBox(height: 6),
            Text(subtitle,
                style: const TextStyle(color: muted),
                textAlign: TextAlign.center),
          ],
        ),
      );
}

class _ApiKeyDialog extends StatefulWidget {
  const _ApiKeyDialog({
    required this.controller,
    required this.initialError,
    required this.onSave,
  });

  final TextEditingController controller;
  final String? initialError;
  final Future<void> Function(String key) onSave;

  @override
  State<_ApiKeyDialog> createState() => _ApiKeyDialogState();
}

class _ApiKeyDialogState extends State<_ApiKeyDialog> {
  bool _obscure = true;
  bool _saving = false;
  late String? _error = widget.initialError;

  Future<void> _save() async {
    final key = widget.controller.text.trim();
    if (key.isEmpty) {
      setState(() => _error = 'Gemini API Key ထည့်သွင်းပါ။');
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      await widget.onSave(key);
      if (mounted) Navigator.of(context).pop();
    } catch (_) {
      if (mounted) {
        setState(() {
          _saving = false;
          _error = 'API Key ကို သိမ်းဆည်းမရပါ။';
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
        title: const Text('Gemini AI Settings'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              controller: widget.controller,
              obscureText: _obscure,
              autocorrect: false,
              enableSuggestions: false,
              decoration: InputDecoration(
                hintText: 'Paste Gemini API Key',
                suffixIcon: IconButton(
                  onPressed: () => setState(() => _obscure = !_obscure),
                  icon: Icon(_obscure ? Icons.visibility : Icons.visibility_off),
                ),
              ),
            ),
            const SizedBox(height: 10),
            const Text(
              'Your key stays in Android secure storage and is not committed to GitHub.',
              style: TextStyle(color: muted, fontSize: 12),
            ),
            if (_error != null) ...[
              const SizedBox(height: 10),
              Text(_error!, style: const TextStyle(color: Colors.redAccent)),
            ],
          ],
        ),
        actions: [
          TextButton(
            onPressed: _saving ? null : () => Navigator.of(context).pop(),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: _saving ? null : _save,
            child: _saving
                ? const SizedBox(
                    width: 17,
                    height: 17,
                    child: CircularProgressIndicator(strokeWidth: 2))
                : const Text('Save'),
          ),
        ],
      );
}
