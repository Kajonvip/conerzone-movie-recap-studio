import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:conerzone_movie_recap_studio/app.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() {
    SharedPreferences.setMockInitialValues({});
  });

  testWidgets('ConerZone rebuilt studio shell renders', (tester) async {
    await tester.pumpWidget(const ConerZoneApp());
    await tester.pumpAndSettle();

    expect(find.text('Movie Recap Studio'), findsOneWidget);
    expect(find.text('Choose Movie Video'), findsOneWidget);
    expect(find.text('Recap workflow'), findsOneWidget);
    expect(find.text('Studio'), findsOneWidget);
    expect(find.text('Projects'), findsNWidgets(2));
    expect(find.text('Tools'), findsOneWidget);
    expect(find.text('Settings'), findsOneWidget);
  });
}
